package com.bookstore.delivery;

import com.bookstore.codsupport.CodIntegrationTestBase;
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
class DeliveryApiIntegrationTest extends CodIntegrationTestBase {

    /** Đơn đã được NVBH xác nhận cho shipper; đợi listener tạo chuyến giao. Trả id chuyến giao. */
    UUID confirmedDelivery(String staff, User shipper, UUID orderId) throws Exception {
        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", shipper.id()))
                .andExpect(status().isOk());
        return await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> findDelivery(shipper, orderId), id -> id != null);
    }

    UUID findDelivery(User shipper, UUID orderId) throws Exception {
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
        var shipper = newUser("SHIPPER");
        var staff = accessTokenFor("SALES_STAFF");
        var order = placeOrder();

        var deliveryId = confirmedDelivery(staff, shipper, order.id());

        getJson("/api/shipper/deliveries?status=AWAITING_PICKUP", shipper.token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].orderNo").value(order.orderNo()))
                .andExpect(jsonPath("$.content[0].codAmount").value(order.total()))
                .andExpect(jsonPath("$.content[0].receiverName").value("Nguyễn Văn A"))
                .andExpect(jsonPath("$.content[0].address").value(ADDRESS));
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
        assertThat(orderStatus(staff, order.id())).isEqualTo("SHIPPING");

        postJson(deliveryUrl(deliveryId) + "/deliver", shipper.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.deliveredAt").isNotEmpty())
                .andExpect(jsonPath("$.actions.length()").value(0));
        assertThat(orderStatus(staff, order.id())).isEqualTo("DELIVERED");
        getJson("/api/orders/" + order.id(), order.customerToken()).andExpect(jsonPath("$.status").value("DELIVERED"));

        // giao rồi thì không thao tác lại được
        postJson(deliveryUrl(deliveryId) + "/deliver", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DELIVERY_INVALID_TRANSITION"));
    }

    @Test
    void customer_return_requires_reason_and_returns_order() throws Exception {
        var shipper = newUser("SHIPPER");
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder().id();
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
        var owner = newUser("SHIPPER");
        var stranger = newUser("SHIPPER");
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder().id();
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
        var shipper = newUser("SHIPPER");
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder().id();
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
        var shipper = newUser("SHIPPER");
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder().id();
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
