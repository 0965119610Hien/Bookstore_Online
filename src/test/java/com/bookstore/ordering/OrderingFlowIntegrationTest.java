package com.bookstore.ordering;

import com.bookstore.ordering.application.OrderProcessingService;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cả ứng dụng trên PostgreSQL thật, đăng nhập bằng JWT thật của identity, địa chỉ thật của profile.
 * Catalog, inventory vẫn là cổng giả (profile test kéo theo fake-ports):
 * giỏ → đặt đơn → NVBH xác nhận → shipper giao (qua OrderFulfillmentPort) → review kiểm tra được quyền đánh giá.
 */
@RecordApplicationEvents
class OrderingFlowIntegrationTest extends IntegrationTestBase {
    // Sách của FakeBookQueryAdapter
    static final String DE_MEN = "00000000-0000-0000-0000-00000000b001";   // 85.000đ
    static final String TAT_DEN = "00000000-0000-0000-0000-00000000b002";  // 60.000đ

    @Autowired OrderProcessingService processing;
    @Autowired OrderFulfillmentPort fulfillment;
    @Autowired PurchaseVerifierPort purchases;
    @Autowired OrderStatsPort stats;
    @Autowired ApplicationEvents events;

    record Customer(UUID id, String token, String addressId) {}

    /** Khách mới: đợi listener của profile tạo hồ sơ, rồi thêm một địa chỉ mặc định. */
    Customer newCustomer() throws Exception {
        var email = uniqueEmail("kh");
        var id = createAccount(email, "CUSTOMER");
        var token = login(email, PASSWORD).get("accessToken").asText();
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> getJson("/api/profile", token).andExpect(status().isOk()));
        var address = bodyOf(postJson("/api/profile/addresses", token, Map.of(
                "receiverName", "Nguyễn Văn A", "receiverPhone", "0905123456", "province", "Đà Nẵng",
                "district", "Hải Châu", "ward", "Hải Châu 1", "street", "12 Lê Duẩn", "isDefault", true))
                .andExpect(status().isCreated()));
        return new Customer(id, token, address.get("id").asText());
    }

    /** Thêm 2 Dế Mèn + 1 Tắt đèn rồi đặt qua API. Trả id đơn. */
    UUID placeOrder(Customer c) throws Exception {
        postJson("/api/cart/items", c.token(), Map.of("bookId", DE_MEN, "quantity", 2)).andExpect(status().isOk());
        postJson("/api/cart/items", c.token(), Map.of("bookId", TAT_DEN, "quantity", 1)).andExpect(status().isOk());
        getJson("/api/checkout/preview", c.token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cart.total").value(260_000)) // 230.000 + 30.000 phí giao
                .andExpect(jsonPath("$.cart.issues.length()").value(0));
        var placed = bodyOf(postJson("/api/orders", c.token(),
                Map.of("addressId", c.addressId(), "expectedTotal", 260_000)).andExpect(status().isCreated()));
        return UUID.fromString(placed.get("id").asText());
    }

    UUID newShipper() {
        return createAccount(uniqueEmail("ship"), "SHIPPER");
    }

    @Test
    void order_goes_from_cart_to_delivered() throws Exception {
        var customer = newCustomer();
        var shipper = newShipper();
        var staff = accessTokenFor("SALES_STAFF");
        var orderId = placeOrder(customer);

        getJson("/api/cart", customer.token()).andExpect(jsonPath("$.lines.length()").value(0));
        getJson("/api/orders/" + orderId, customer.token())
                .andExpect(jsonPath("$.shippingAddress").value("12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng"))
                .andExpect(jsonPath("$.actions[0]").value("CANCEL"));

        getJson("/api/staff/shippers", staff).andExpect(jsonPath("$[?(@.id == '" + shipper + "')]").exists());
        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", shipper))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.history[1].actorRole").value("SALES_STAFF"));

        fulfillment.markShipping(orderId, shipper);
        fulfillment.markDelivered(orderId, shipper);

        var detail = bodyOf(getJson("/api/orders/" + orderId, customer.token())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.actions.length()").value(0))
                .andExpect(jsonPath("$.history.length()").value(4)));

        assertThat(events.stream(OrderConfirmed.class).filter(e -> e.orderId().equals(orderId)))
                .singleElement().satisfies(e -> {
                    assertThat(e.shipperId()).isEqualTo(shipper);
                    assertThat(e.customerId()).isEqualTo(customer.id());
                    assertThat(e.codAmount()).isEqualTo(260_000);
                });
        assertThat(events.stream(OrderDelivered.class).filter(e -> e.orderId().equals(orderId))).hasSize(1);

        var lineId = UUID.fromString(detail.get("lines").get(0).get("id").asText());
        assertThat(purchases.hasDelivered(customer.id(), lineId)).isTrue();
        assertThat(stats.countByStatus().get("DELIVERED")).isPositive();
    }

    @Test
    void customers_see_only_their_own_orders_and_cancel_with_reason() throws Exception {
        var owner = newCustomer();
        var other = newCustomer();
        var orderId = placeOrder(owner);

        getJson("/api/orders/" + orderId, other.token()).andExpect(status().isNotFound());
        postJson("/api/orders/" + orderId + "/cancel", other.token(), Map.of("reason", "Đặt nhầm"))
                .andExpect(status().isNotFound());
        postJson("/api/orders/" + orderId + "/cancel", owner.token(), Map.of("reason", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());

        postJson("/api/orders/" + orderId + "/cancel", owner.token(), Map.of("reason", "Đặt nhầm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.reason").value("Đặt nhầm"));
        assertThat(events.stream(OrderCancelled.class).filter(e -> e.orderId().equals(orderId)))
                .singleElement().satisfies(e -> assertThat(e.wasConfirmed()).isFalse());
    }

    @Test
    void address_of_another_account_cannot_be_used() throws Exception {
        var customer = newCustomer();
        var stranger = newCustomer();
        postJson("/api/cart/items", customer.token(), Map.of("bookId", DE_MEN, "quantity", 1)).andExpect(status().isOk());

        postJson("/api/orders", customer.token(), Map.of("addressId", stranger.addressId(), "expectedTotal", 115_000))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_ADDRESS_NOT_FOUND"));
    }

    @Test
    void roles_are_enforced_with_real_tokens() throws Exception {
        var customer = newCustomer();
        getJson("/api/cart", null).andExpect(status().isUnauthorized());
        getJson("/api/staff/orders", customer.token()).andExpect(status().isForbidden());
        getJson("/api/cart", accessTokenFor("SALES_STAFF")).andExpect(status().isForbidden());
        getJson("/api/staff/orders?status=PENDING", accessTokenFor("ADMIN")).andExpect(status().isOk());
    }

    @Test
    void wrong_shipper_cannot_pick_up_and_returned_needs_reason() throws Exception {
        var orderId = placeOrder(newCustomer());
        var shipper = newShipper();
        processing.confirm(orderId, createAccount(uniqueEmail("admin"), "ADMIN"), "ADMIN", shipper);

        assertThatThrownBy(() -> fulfillment.markShipping(orderId, newShipper()))
                .isInstanceOf(DomainException.class).hasMessageContaining("shipper");
        fulfillment.markShipping(orderId, shipper);
        assertThatThrownBy(() -> fulfillment.markReturned(orderId, shipper, " ")).isInstanceOf(DomainException.class);
        fulfillment.markReturned(orderId, shipper, "Sách bị rách bìa");

        assertThat(events.stream(OrderReturned.class).filter(e -> e.orderId().equals(orderId)))
                .singleElement().satisfies(e -> assertThat(e.reason()).isEqualTo("Sách bị rách bìa"));
    }

    @Test
    void only_active_shippers_can_be_assigned() throws Exception {
        var orderId = placeOrder(newCustomer());
        var staff = accessTokenFor("SALES_STAFF");
        var notShipper = createAccount(uniqueEmail("kh"), "CUSTOMER");

        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", notShipper))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ORDER_SHIPPER_INVALID"));
    }
}
