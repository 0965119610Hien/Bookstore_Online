package com.bookstore.dashboard;

import com.bookstore.codsupport.CodIntegrationTestBase;
import com.bookstore.ordering.OrderFulfillmentPort;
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
class DashboardApiIntegrationTest extends CodIntegrationTestBase {

    @Autowired OrderFulfillmentPort fulfillment;

    JsonNode dashboard(String admin) throws Exception {
        return bodyOf(getJson("/api/admin/dashboard?top=50", admin).andExpect(status().isOk()));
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

    static long at(JsonNode view, String group, String field) {
        return view.get(group).get(field).asLong();
    }

    @Test
    void delivered_and_remitted_order_shows_up_in_dashboard() throws Exception {
        var admin = accessTokenFor("ADMIN");
        var staff = accessTokenFor("SALES_STAFF");
        var shipper = newUser("SHIPPER").id();
        var before = dashboard(admin);

        var order = placeOrder();
        postJson("/api/staff/orders/" + order.id() + "/confirm", staff, Map.of("shipperId", shipper))
                .andExpect(status().isOk());
        await().atMost(WAIT).until(() -> bodyOf(getJson("/api/staff/payments?q=" + order.orderNo(), staff))
                .get("page").get("totalElements").asLong() == 1);
        fulfillment.markShipping(order.id(), shipper);
        fulfillment.markDelivered(order.id(), shipper);

        await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> shipperRow(dashboard(admin), shipper) != null);
        var delivered = dashboard(admin);
        assertThat(at(delivered, "revenue", "orderCount") - at(before, "revenue", "orderCount")).isEqualTo(1);
        assertThat(at(delivered, "revenue", "subtotal") - at(before, "revenue", "subtotal")).isEqualTo(order.subtotal());
        assertThat(at(delivered, "revenue", "total") - at(before, "revenue", "total")).isEqualTo(order.total());
        assertThat(at(delivered, "ordersByStatus", "DELIVERED") - at(before, "ordersByStatus", "DELIVERED"))
                .isEqualTo(1);
        assertThat(bookQuantity(delivered, order.bookId()) - bookQuantity(before, order.bookId())).isEqualTo(1);
        assertThat(at(delivered, "cash", "outstandingAmount") - at(before, "cash", "outstandingAmount"))
                .isEqualTo(order.total());
        assertThat(shipperRow(delivered, shipper).get("amount").asLong()).isEqualTo(order.total());

        var paymentId = bodyOf(getJson("/api/staff/payments?status=COLLECTED&shipperId=" + shipper, staff))
                .get("content").get(0).get("id").asText();
        postJson("/api/staff/payments/" + paymentId + "/remit", staff, null).andExpect(status().isOk());

        var remitted = dashboard(admin);
        assertThat(shipperRow(remitted, shipper)).isNull();
        assertThat(at(remitted, "cash", "outstandingAmount"))
                .isEqualTo(at(delivered, "cash", "outstandingAmount") - order.total());
        assertThat(at(remitted, "cash", "remittedAmount") - at(delivered, "cash", "remittedAmount"))
                .isEqualTo(order.total());
        assertThat(at(remitted, "cash", "remittedCount") - at(delivered, "cash", "remittedCount")).isEqualTo(1);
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
