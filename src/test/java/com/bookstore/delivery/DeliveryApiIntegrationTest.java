package com.bookstore.delivery;

import com.bookstore.testsupport.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cả ứng dụng trên PostgreSQL thật, JWT thật, ordering thật (catalog, inventory vẫn là cổng giả của profile test):
 * NVBH xác nhận đơn → delivery tạo chuyến giao → shipper nhận hàng, giao xong / khách trả → đơn đổi trạng thái theo.
 */
class DeliveryApiIntegrationTest extends IntegrationTestBase {
    // Sách của FakeBookQueryAdapter (ordering, profile fake-ports)
    static final String DE_MEN = "00000000-0000-0000-0000-00000000b001";   // 85.000đ
    static final String TAT_DEN = "00000000-0000-0000-0000-00000000b002";  // 60.000đ
    static final Duration WAIT = Duration.ofSeconds(15);

    record Customer(UUID id, String token, String addressId) {}

    record Shipper(UUID id, String token) {}

    // ---------------------------------------------------------------- dữ liệu mẫu

    /** Khách mới: đợi listener của profile tạo hồ sơ, rồi thêm một địa chỉ mặc định. */
    Customer newCustomer() throws Exception {
        var email = uniqueEmail("kh");
        var id = createAccount(email, "CUSTOMER");
        var token = login(email, PASSWORD).get("accessToken").asText();
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> getJson("/api/profile", token).andExpect(status().isOk()));
        var address = bodyOf(postJson("/api/profile/addresses", token, Map.of(
                "receiverName", "Nguyễn Văn A", "receiverPhone", "0905123456", "province", "Đà Nẵng",
                "district", "Hải Châu", "ward", "Hải Châu 1", "street", "12 Lê Duẩn", "isDefault", true))
                .andExpect(status().isCreated()));
        return new Customer(id, token, address.get("id").asText());
    }

    Shipper newShipper() throws Exception {
        var email = uniqueEmail("ship");
        var id = createAccount(email, "SHIPPER");
        return new Shipper(id, login(email, PASSWORD).get("accessToken").asText());
    }

    /** Đặt 2 Dế Mèn + 1 Tắt đèn (230.000 + 30.000 phí giao = 260.000). Mọi thao tác đặt đơn gom ở đây. */
    UUID placeOrder(Customer c) throws Exception {
        postJson("/api/cart/items", c.token(), Map.of("bookId", DE_MEN, "quantity", 2)).andExpect(status().isOk());
        postJson("/api/cart/items", c.token(), Map.of("bookId", TAT_DEN, "quantity", 1)).andExpect(status().isOk());
        var placed = bodyOf(postJson("/api/orders", c.token(),
                Map.of("addressId", c.addressId(), "expectedTotal", 260_000)).andExpect(status().isCreated()));
        return UUID.fromString(placed.get("id").asText());
    }

    /** Đơn đã được NVBH xác nhận cho shipper; đợi listener tạo chuyến giao. Trả id chuyến giao. */
    UUID confirmedDelivery(String staff, Shipper shipper, UUID orderId) throws Exception {
        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", shipper.id()))
                .andExpect(status().isOk());
        return await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> findDelivery(shipper, orderId), id -> id != null);
    }

    UUID findDelivery(Shipper shipper, UUID orderId) throws Exception {
        var page = bodyOf(getJson("/api/shipper/deliveries?size=50", shipper.token()).andExpect(status().isOk()));
        for (JsonNode row : page.get("content")) {
            if (row.get("orderId").asText().equals(orderId.toString())) {
                return UUID.fromString(row.get("id").asText());
            }
        }
        return null;
    }

    String orderStatus(String staff, UUID orderId) throws Exception {
        return bodyOf(getJson("/api/staff/orders/" + orderId, staff).andExpect(status().isOk())).get("status").asText();
    }

    String deliveryUrl(UUID deliveryId) {
        return "/api/shipper/deliveries/" + deliveryId;
    }

    // ---------------------------------------------------------------- kịch bản

    @Test
    void confirmed_order_is_delivered_by_assigned_shipper() throws Exception {
        var customer = newCustomer();
        var shipper = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(customer);
        var orderNo = bodyOf(getJson("/api/staff/orders/" + orderId, staff)).get("orderNo").asText();

        var deliveryId = confirmedDelivery(staff, shipper, orderId);

        getJson("/api/shipper/deliveries?status=AWAITING_PICKUP", shipper.token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].orderNo").value(orderNo))
                .andExpect(jsonPath("$.content[0].codAmount").value(260000))
                .andExpect(jsonPath("$.content[0].receiverName").value("Nguyễn Văn A"))
                .andExpect(jsonPath("$.content[0].address").value("12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng"));
        getJson(deliveryUrl(deliveryId), shipper.token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_PICKUP"))
                .andExpect(jsonPath("$.actions[0]").value("PICK_UP"));

        postJson(deliveryUrl(deliveryId) + "/pick-up", shipper.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.pickedUpAt").isNotEmpty())
                .andExpect(jsonPath("$.actions[0]").value("DELIVER"))
                .andExpect(jsonPath("$.actions[1]").value("RETURN"));
        assertThat(orderStatus(staff, orderId)).isEqualTo("SHIPPING");

        postJson(deliveryUrl(deliveryId) + "/deliver", shipper.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.deliveredAt").isNotEmpty())
                .andExpect(jsonPath("$.actions.length()").value(0));
        assertThat(orderStatus(staff, orderId)).isEqualTo("DELIVERED");
        getJson("/api/orders/" + orderId, customer.token()).andExpect(jsonPath("$.status").value("DELIVERED"));

        // giao rồi thì không thao tác lại được
        postJson(deliveryUrl(deliveryId) + "/deliver", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DELIVERY_INVALID_TRANSITION"));
    }

    @Test
    void customer_return_requires_reason_and_returns_order() throws Exception {
        var shipper = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(newCustomer());
        var deliveryId = confirmedDelivery(staff, shipper, orderId);
        postJson(deliveryUrl(deliveryId) + "/pick-up", shipper.token(), null).andExpect(status().isOk());

        postJson(deliveryUrl(deliveryId) + "/return", shipper.token(), Map.of("reason", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
        assertThat(orderStatus(staff, orderId)).isEqualTo("SHIPPING");

        postJson(deliveryUrl(deliveryId) + "/return", shipper.token(), Map.of("reason", "Sách bị rách bìa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.reason").value("Sách bị rách bìa"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());
        getJson("/api/staff/orders/" + orderId, staff)
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.reason").value("Sách bị rách bìa"));
    }

    @Test
    void shipper_cannot_see_or_touch_another_shippers_delivery() throws Exception {
        var owner = newShipper();
        var stranger = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(newCustomer());
        var deliveryId = confirmedDelivery(staff, owner, orderId);

        assertThat(findDelivery(stranger, orderId)).isNull();
        getJson(deliveryUrl(deliveryId), stranger.token())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DELIVERY_NOT_FOUND"));
        postJson(deliveryUrl(deliveryId) + "/pick-up", stranger.token(), null).andExpect(status().isNotFound());
        postJson(deliveryUrl(deliveryId) + "/return", stranger.token(), Map.of("reason", "Không ưng"))
                .andExpect(status().isNotFound());

        assertThat(orderStatus(staff, orderId)).isEqualTo("CONFIRMED");
        getJson(deliveryUrl(deliveryId), owner.token()).andExpect(jsonPath("$.status").value("AWAITING_PICKUP"));
    }

    @Test
    void staff_cancel_after_confirm_cancels_delivery_and_blocks_pick_up() throws Exception {
        var shipper = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(newCustomer());
        var deliveryId = confirmedDelivery(staff, shipper, orderId);

        postJson("/api/staff/orders/" + orderId + "/cancel", staff, Map.of("reason", "Khách gọi điện hủy"))
                .andExpect(status().isOk());
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100)).untilAsserted(() ->
                getJson(deliveryUrl(deliveryId), shipper.token())
                        .andExpect(jsonPath("$.status").value("CANCELLED"))
                        .andExpect(jsonPath("$.reason").value("Khách gọi điện hủy"))
                        .andExpect(jsonPath("$.actions.length()").value(0)));

        postJson(deliveryUrl(deliveryId) + "/pick-up", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DELIVERY_INVALID_TRANSITION"));
        assertThat(orderStatus(staff, orderId)).isEqualTo("CANCELLED");
    }

    @Test
    void staff_fail_while_shipping_fails_delivery() throws Exception {
        var shipper = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(newCustomer());
        var deliveryId = confirmedDelivery(staff, shipper, orderId);
        postJson(deliveryUrl(deliveryId) + "/pick-up", shipper.token(), null).andExpect(status().isOk());

        postJson("/api/staff/orders/" + orderId + "/fail", staff, Map.of("reason", "Không liên lạc được người nhận"))
                .andExpect(status().isOk());
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100)).untilAsserted(() ->
                getJson(deliveryUrl(deliveryId), shipper.token())
                        .andExpect(jsonPath("$.status").value("FAILED"))
                        .andExpect(jsonPath("$.reason").value("Không liên lạc được người nhận")));

        postJson(deliveryUrl(deliveryId) + "/deliver", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity());
        assertThat(orderStatus(staff, orderId)).isEqualTo("FAILED");
    }

    @Test
    void non_shipper_roles_are_forbidden() throws Exception {
        getJson("/api/shipper/deliveries", accessTokenFor("CUSTOMER")).andExpect(status().isForbidden());
        getJson("/api/shipper/deliveries", accessTokenFor("SALES_STAFF")).andExpect(status().isForbidden());
        getJson("/api/shipper/deliveries", accessTokenFor("ADMIN")).andExpect(status().isForbidden());
        getJson("/api/shipper/deliveries", null).andExpect(status().isUnauthorized());
    }
}
