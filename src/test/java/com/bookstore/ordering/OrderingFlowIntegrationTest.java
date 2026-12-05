package com.bookstore.ordering;

import com.bookstore.ordering.application.OrderProcessingService;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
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
 * Cả ứng dụng trên PostgreSQL thật, không cổng giả: JWT của identity, địa chỉ của profile, sách của catalog, tồn của
 * inventory. Giỏ → đặt đơn (giữ kho) → NVBH xác nhận → shipper giao (qua OrderFulfillmentPort) → review kiểm tra được
 * quyền đánh giá.
 */
@RecordApplicationEvents
class OrderingFlowIntegrationTest extends IntegrationTestBase {
    String deMen;   // 85.000đ, 20 cuốn
    String tatDen;  // 60.000đ, 20 cuốn

    @Autowired OrderProcessingService processing;
    @Autowired OrderFulfillmentPort fulfillment;
    @Autowired PurchaseVerifierPort purchases;
    @Autowired OrderStatsPort stats;
    @Autowired ApplicationEvents events;

    record Customer(UUID id, String token, String addressId) {}

    /** Mỗi test có sách riêng, nên tồn kho của test này không ảnh hưởng test khác. */
    @BeforeEach
    void books() throws Exception {
        deMen = createBookInStock("Dế Mèn phiêu lưu ký", 85_000, 20).toString();
        tatDen = createBookInStock("Tắt đèn", 60_000, 20).toString();
    }

    Map<String, Object> stock(String bookId) {
        return jdbc.queryForMap("select on_hand, reserved from inventory.stock_items where book_id = ?::uuid", bookId);
    }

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
        postJson("/api/cart/items", c.token(), Map.of("bookId", deMen, "quantity", 2)).andExpect(status().isOk());
        postJson("/api/cart/items", c.token(), Map.of("bookId", tatDen, "quantity", 1)).andExpect(status().isOk());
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
        assertThat(stock(deMen)).containsEntry("on_hand", 20).containsEntry("reserved", 2);
        getJson("/api/orders/" + orderId, customer.token())
                .andExpect(jsonPath("$.shippingAddress").value("12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng"))
                .andExpect(jsonPath("$.actions[0]").value("CANCEL"));

        getJson("/api/staff/shippers", staff).andExpect(jsonPath("$[?(@.id == '" + shipper + "')]").exists());
        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", shipper))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.history[1].actorRole").value("SALES_STAFF"));

        fulfillment.markShipping(orderId, shipper);
        assertThat(stock(deMen)).containsEntry("on_hand", 18).containsEntry("reserved", 0);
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
    void best_sellers_are_public_count_delivered_copies_and_skip_hidden_books() throws Exception {
        var customer = newCustomer();
        var shipper = newShipper();
        postJson("/api/cart/items", customer.token(), Map.of("bookId", deMen, "quantity", 5)).andExpect(status().isOk());
        var placed = bodyOf(postJson("/api/orders", customer.token(),
                Map.of("addressId", customer.addressId(), "expectedTotal", 425_000)).andExpect(status().isCreated()));
        var orderId = UUID.fromString(placed.get("id").asText());
        var bestSeller = "$[?(@.bookId == '" + deMen + "')]";

        getJson("/api/books/best-sellers?limit=20", null).andExpect(status().isOk())
                .andExpect(jsonPath(bestSeller).doesNotExist());   // chưa giao thì chưa tính

        processing.confirm(orderId, createAccount(uniqueEmail("sales"), "SALES_STAFF"), "SALES_STAFF", shipper);
        fulfillment.markShipping(orderId, shipper);
        fulfillment.markDelivered(orderId, shipper);

        getJson("/api/books/best-sellers?limit=20", null).andExpect(status().isOk())
                .andExpect(jsonPath(bestSeller + ".title").value("Dế Mèn phiêu lưu ký"))
                .andExpect(jsonPath(bestSeller + ".soldQuantity").value(5))
                .andExpect(jsonPath(bestSeller + ".price").value(85_000))
                .andExpect(jsonPath(bestSeller + ".availableQuantity").value(15));

        hideBook(UUID.fromString(deMen));
        getJson("/api/books/best-sellers?limit=20", null).andExpect(status().isOk())
                .andExpect(jsonPath(bestSeller).doesNotExist());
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
        assertThat(stock(deMen)).containsEntry("on_hand", 20).containsEntry("reserved", 0);
    }

    @Test
    void hidden_and_short_books_block_checkout_with_named_issues() throws Exception {
        var customer = newCustomer();
        var lastCopies = createBookInStock("Số đỏ", 72_000, 2).toString();
        postJson("/api/cart/items", customer.token(), Map.of("bookId", lastCopies, "quantity", 3))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CART_OUT_OF_STOCK"));
        postJson("/api/cart/items", customer.token(), Map.of("bookId", lastCopies, "quantity", 2)).andExpect(status().isOk());
        postJson("/api/cart/items", customer.token(), Map.of("bookId", deMen, "quantity", 1)).andExpect(status().isOk());

        hideBook(UUID.fromString(deMen));
        // Người khác mua 1 trong 2 cuốn cuối, giỏ của khách còn 2 nhưng chỉ còn bán được 1
        var other = newCustomer();
        postJson("/api/cart/items", other.token(), Map.of("bookId", lastCopies, "quantity", 1)).andExpect(status().isOk());
        postJson("/api/orders", other.token(), Map.of("addressId", other.addressId(), "expectedTotal", 102_000))
                .andExpect(status().isCreated());

        postJson("/api/orders", customer.token(), Map.of("addressId", customer.addressId(), "expectedTotal", 259_000))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CHECKOUT_REJECTED"))
                .andExpect(jsonPath("$.issues[?(@.type == 'BOOK_UNAVAILABLE')].title").value("Dế Mèn phiêu lưu ký"))
                .andExpect(jsonPath("$.issues[?(@.type == 'OUT_OF_STOCK')].available").value(1));
        assertThat(stock(lastCopies)).containsEntry("on_hand", 2).containsEntry("reserved", 1);
    }

    @Test
    void address_of_another_account_cannot_be_used() throws Exception {
        var customer = newCustomer();
        var stranger = newCustomer();
        postJson("/api/cart/items", customer.token(), Map.of("bookId", deMen, "quantity", 1)).andExpect(status().isOk());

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
