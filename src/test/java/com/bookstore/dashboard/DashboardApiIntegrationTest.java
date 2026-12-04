package com.bookstore.dashboard;

import com.bookstore.ordering.OrderFulfillmentPort;
import com.bookstore.testsupport.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Dashboard trên ứng dụng đầy đủ: số liệu đọc thật từ ordering và payment qua các cổng thống kê.
 * DB dùng chung với test khác nên so <b>chênh lệch</b> trước/sau, không so số tuyệt đối.
 */
class DashboardApiIntegrationTest extends IntegrationTestBase {
    static final String DE_MEN = "00000000-0000-0000-0000-00000000b001";   // 85.000đ
    static final String TAT_DEN = "00000000-0000-0000-0000-00000000b002";  // 60.000đ
    static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired OrderFulfillmentPort fulfillment;

    JsonNode dashboard(String admin) throws Exception {
        return bodyOf(getJson("/api/admin/dashboard?top=50", admin).andExpect(status().isOk()));
    }

    UUID shipperId() {
        return createAccount(uniqueEmail("ship"), "SHIPPER");
    }

    /** Khách đặt 2 Dế Mèn + 1 Tắt đèn (260.000 gồm phí giao). Trả id đơn. */
    UUID placeOrder() throws Exception {
        var email = uniqueEmail("kh");
        createAccount(email, "CUSTOMER");
        var token = login(email, PASSWORD).get("accessToken").asText();
        await().atMost(WAIT).untilAsserted(() -> getJson("/api/profile", token).andExpect(status().isOk()));
        var address = bodyOf(postJson("/api/profile/addresses", token, Map.of(
                "receiverName", "Nguyễn Văn A", "receiverPhone", "0905123456", "province", "Đà Nẵng",
                "district", "Hải Châu", "ward", "Hải Châu 1", "street", "12 Lê Duẩn", "isDefault", true))
                .andExpect(status().isCreated())).get("id").asText();
        postJson("/api/cart/items", token, Map.of("bookId", DE_MEN, "quantity", 2)).andExpect(status().isOk());
        postJson("/api/cart/items", token, Map.of("bookId", TAT_DEN, "quantity", 1)).andExpect(status().isOk());
        return UUID.fromString(bodyOf(postJson("/api/orders", token,
                Map.of("addressId", address, "expectedTotal", 260_000)).andExpect(status().isCreated()))
                .get("id").asText());
    }

    static long bookQuantity(JsonNode view, String bookId) {
        for (var row : view.get("bestSellers")) {
            if (row.get("bookId").asText().equals(bookId)) {
                return row.get("quantity").asLong();
            }
        }
        return 0;
    }

    static JsonNode shipperRow(JsonNode view, UUID shipperId) {
        for (var row : view.get("cash").get("outstandingByShipper")) {
            if (row.get("shipperId").asText().equals(shipperId.toString())) {
                return row;
            }
        }
        return null;
    }

    @Test
    void delivered_and_remitted_order_shows_up_in_dashboard() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var staff = accessTokenFor("SALES_STAFF");
        var shipper = shipperId();
        var before = dashboard(admin);

        var orderId = placeOrder();
        postJson("/api/staff/orders/" + orderId + "/confirm", staff, Map.of("shipperId", shipper))
                .andExpect(status().isOk());
        await().atMost(WAIT).until(() -> bodyOf(getJson("/api/staff/payments?q="
                + bodyOf(getJson("/api/staff/orders/" + orderId, staff)).get("orderNo").asText(), staff))
                .get("page").get("totalElements").asLong() == 1);
        fulfillment.markShipping(orderId, shipper);
        fulfillment.markDelivered(orderId, shipper);

        await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> shipperRow(dashboard(admin), shipper) != null);
        var delivered = dashboard(admin);
        assertThat(delivered.get("revenue").get("orderCount").asLong() - before.get("revenue").get("orderCount").asLong())
                .isEqualTo(1);
        assertThat(delivered.get("revenue").get("subtotal").asLong() - before.get("revenue").get("subtotal").asLong())
                .isEqualTo(230_000);
        assertThat(delivered.get("revenue").get("total").asLong() - before.get("revenue").get("total").asLong())
                .isEqualTo(260_000);
        assertThat(delivered.get("ordersByStatus").get("DELIVERED").asLong()
                - before.get("ordersByStatus").get("DELIVERED").asLong()).isEqualTo(1);
        assertThat(bookQuantity(delivered, DE_MEN) - bookQuantity(before, DE_MEN)).isEqualTo(2);
        assertThat(bookQuantity(delivered, TAT_DEN) - bookQuantity(before, TAT_DEN)).isEqualTo(1);
        assertThat(delivered.get("cash").get("outstandingAmount").asLong()
                - before.get("cash").get("outstandingAmount").asLong()).isEqualTo(260_000);
        assertThat(shipperRow(delivered, shipper).get("amount").asLong()).isEqualTo(260_000);

        var paymentId = bodyOf(getJson("/api/staff/payments?status=COLLECTED&shipperId=" + shipper, staff))
                .get("content").get(0).get("id").asText();
        postJson("/api/staff/payments/" + paymentId + "/remit", staff, null).andExpect(status().isOk());

        var remitted = dashboard(admin);
        assertThat(shipperRow(remitted, shipper)).isNull();
        assertThat(remitted.get("cash").get("outstandingAmount").asLong())
                .isEqualTo(delivered.get("cash").get("outstandingAmount").asLong() - 260_000);
        assertThat(remitted.get("cash").get("remittedAmount").asLong()
                - delivered.get("cash").get("remittedAmount").asLong()).isEqualTo(260_000);
        assertThat(remitted.get("cash").get("remittedCount").asLong()
                - delivered.get("cash").get("remittedCount").asLong()).isEqualTo(1);
    }

    @Test
    void dashboard_has_all_order_statuses_and_rejects_bad_range() throws Exception {
        var admin = accessTokenFor("ADMIN");
        getJson("/api/admin/dashboard", admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordersByStatus.length()").value(8))
                .andExpect(jsonPath("$.range.zone").value("Asia/Ho_Chi_Minh"));
        getJson("/api/admin/dashboard?from=2026-12-05&to=2026-12-01", admin)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DASHBOARD_RANGE_INVALID"));
    }

    @Test
    void only_admin_can_see_dashboard() throws Exception {
        getJson("/api/admin/dashboard", accessTokenFor("SALES_STAFF")).andExpect(status().isForbidden());
        getJson("/api/admin/dashboard", accessTokenFor("SHIPPER")).andExpect(status().isForbidden());
        getJson("/api/admin/dashboard", accessTokenFor("CUSTOMER")).andExpect(status().isForbidden());
        getJson("/api/admin/dashboard", null).andExpect(status().isUnauthorized());
    }
}
