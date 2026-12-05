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
 * Toàn luồng COD qua API thật của cả 4 module (ordering, delivery, payment, dashboard), theo TONG_HOP mục 9:
 * khách đặt → NVBH xác nhận → shipper nhận hàng, giao xong → NVBH xác nhận nộp tiền → Admin xem số liệu,
 * cùng các nhánh khách trả, giao thất bại, hủy sau xác nhận. Không còn cổng giả: catalog, inventory cũng thật.
 * <p>
 * DB dùng chung với test khác nên số liệu dashboard so chênh lệch trước/sau.
 */
class CodFulfillmentFlowIntegrationTest extends CodIntegrationTestBase {
    /** Một đơn đã xác nhận: id chuyến giao và id khoản thu do listener tạo. */
    record Confirmed(PlacedOrder order, UUID deliveryId, UUID paymentId) {}

    /** NVBH xác nhận cho shipper; đợi delivery và payment cùng nghe OrderConfirmed. */
    Confirmed confirm(User staff, User shipper, PlacedOrder order) throws Exception {
        postJson("/api/staff/orders/" + order.id() + "/confirm", staff.token(), Map.of("shipperId", shipper.id()))
                .andExpect(status().isOk());
        var deliveryId = await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> deliveryOf(shipper, order), id -> id != null);
        var paymentId = await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> paymentOf(staff, order), id -> id != null);
        return new Confirmed(order, deliveryId, paymentId);
    }

    UUID deliveryOf(User shipper, PlacedOrder order) throws Exception {
        for (JsonNode row : bodyOf(getJson("/api/shipper/deliveries?size=50", shipper.token())).get("content")) {
            if (row.get("orderId").asText().equals(order.id().toString())) {
                return UUID.fromString(row.get("id").asText());
            }
        }
        return null;
    }

    UUID paymentOf(User staff, PlacedOrder order) throws Exception {
        for (JsonNode row : bodyOf(getJson("/api/staff/payments?q=" + order.orderNo(), staff.token())).get("content")) {
            if (row.get("orderId").asText().equals(order.id().toString())) {
                return UUID.fromString(row.get("id").asText());
            }
        }
        return null;
    }

    String delivery(UUID deliveryId) {
        return "/api/shipper/deliveries/" + deliveryId;
    }

    String orderStatus(User staff, PlacedOrder order) throws Exception {
        return bodyOf(getJson("/api/staff/orders/" + order.id(), staff.token())).get("status").asText();
    }

    JsonNode payment(User staff, UUID paymentId) throws Exception {
        return bodyOf(getJson("/api/staff/payments/" + paymentId, staff.token()).andExpect(status().isOk()));
    }

    void awaitPayment(User staff, UUID paymentId, String expected) {
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> assertThat(payment(staff, paymentId).get("status").asText()).isEqualTo(expected));
    }

    JsonNode dashboard(User admin) throws Exception {
        return bodyOf(getJson("/api/admin/dashboard?top=50", admin.token()).andExpect(status().isOk()));
    }

    static long at(JsonNode node, String... path) {
        var n = node;
        for (var p : path) {
            n = n.get(p);
        }
        return n.asLong();
    }

    /** Tồn kho hiện tại của sách trong đơn (API kho của NVBH): [onHand, reserved]. */
    int[] stock(User staff, PlacedOrder order) throws Exception {
        var s = bodyOf(getJson("/api/staff/inventory/" + order.bookId(), staff.token()).andExpect(status().isOk()));
        return new int[] {s.get("onHand").asInt(), s.get("reserved").asInt()};
    }

    /** Khách đánh giá dòng đơn đầu tiên. */
    org.springframework.test.web.servlet.ResultActions review(PlacedOrder order) throws Exception {
        var lineId = bodyOf(getJson("/api/orders/" + order.id(), order.customerToken()).andExpect(status().isOk()))
                .get("lines").get(0).get("id").asText();
        return postJson("/api/account/reviews/order-items/" + lineId, order.customerToken(),
                Map.of("rating", 5, "comment", "Giao nhanh, sách đẹp"));
    }

    // ---------------------------------------------------------------- luồng chính

    @Test
    void happy_path_order_to_remitted_cash_and_dashboard() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var admin = newUser("ADMIN");
        var before = dashboard(admin);

        // 1. NVBH xác nhận → chuyến giao AWAITING_PICKUP, khoản thu PENDING = tổng đơn
        var c = confirm(staff, shipper, placeOrder());
        // kho: đơn 1 cuốn trên sách 5 cuốn → đang giữ 1, chưa xuất
        assertThat(stock(staff, c.order())).containsExactly(5, 1);
        getJson(delivery(c.deliveryId()), shipper.token())
                .andExpect(jsonPath("$.status").value("AWAITING_PICKUP"))
                .andExpect(jsonPath("$.orderNo").value(c.order().orderNo()))
                .andExpect(jsonPath("$.receiverName").value("Nguyễn Văn A"))
                .andExpect(jsonPath("$.receiverPhone").value("0905123456"))
                .andExpect(jsonPath("$.address").value(ADDRESS))
                .andExpect(jsonPath("$.codAmount").value(c.order().total()));
        var opened = payment(staff, c.paymentId());
        assertThat(opened.get("status").asText()).isEqualTo("PENDING");
        assertThat(opened.get("amount").asLong()).isEqualTo(c.order().total());
        assertThat(opened.get("method").asText()).isEqualTo("CASH");
        assertThat(orderStatus(staff, c.order())).isEqualTo("CONFIRMED");

        // 2. Shipper nhận hàng → đơn SHIPPING, tiền vẫn PENDING
        postJson(delivery(c.deliveryId()) + "/pick-up", shipper.token(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_TRANSIT"));
        assertThat(orderStatus(staff, c.order())).isEqualTo("SHIPPING");
        assertThat(payment(staff, c.paymentId()).get("status").asText()).isEqualTo("PENDING");
        assertThat(stock(staff, c.order())).as("nhận hàng thì chốt xuất kho").containsExactly(4, 0);
        review(c.order()).andExpect(status().is4xxClientError()); // chưa giao thì chưa được đánh giá

        // 3. Giao xong → đơn DELIVERED, tiền COLLECTED do chính shipper này giữ
        postJson(delivery(c.deliveryId()) + "/deliver", shipper.token(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"));
        assertThat(orderStatus(staff, c.order())).isEqualTo("DELIVERED");
        assertThat(stock(staff, c.order())).as("giao xong thì kho giữ nguyên").containsExactly(4, 0);
        review(c.order()).andExpect(status().isCreated());
        awaitPayment(staff, c.paymentId(), "COLLECTED");
        assertThat(payment(staff, c.paymentId()).get("collectedBy").asText()).isEqualTo(shipper.id().toString());
        getJson("/api/staff/payments/outstanding", staff.token())
                .andExpect(jsonPath("$[?(@.shipperId == '" + shipper.id() + "')].amount")
                        .value(Math.toIntExact(c.order().total())));

        var delivered = dashboard(admin);
        assertThat(at(delivered, "revenue", "orderCount") - at(before, "revenue", "orderCount")).isEqualTo(1);
        assertThat(at(delivered, "revenue", "total") - at(before, "revenue", "total")).isEqualTo(c.order().total());
        assertThat(at(delivered, "ordersByStatus", "DELIVERED") - at(before, "ordersByStatus", "DELIVERED"))
                .isEqualTo(1);
        assertThat(at(delivered, "cash", "outstandingAmount") - at(before, "cash", "outstandingAmount"))
                .isEqualTo(c.order().total());

        // 4. NVBH xác nhận nhận tiền → REMITTED, có nhật ký, dashboard chuyển từ "đang giữ" sang "đã nộp"
        postJson("/api/staff/payments/" + c.paymentId() + "/remit", staff.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMITTED"))
                .andExpect(jsonPath("$.remittedTo").value(staff.id().toString()));
        assertThat(jdbc.queryForObject("select count(*) from shared.audit_logs where action = 'CASH_REMITTED' "
                + "and entity_id = ?", Long.class, c.paymentId().toString())).isEqualTo(1);

        var remitted = dashboard(admin);
        assertThat(at(remitted, "cash", "outstandingAmount")).isEqualTo(at(delivered, "cash", "outstandingAmount") - c.order().total());
        assertThat(at(remitted, "cash", "remittedAmount") - at(delivered, "cash", "remittedAmount"))
                .isEqualTo(c.order().total());

        // Dashboard chỉ cho Admin
        getJson("/api/admin/dashboard", staff.token()).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- nhánh phụ

    @Test
    void customer_return_needs_reason_then_order_delivery_and_cash_all_close() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var c = confirm(staff, shipper, placeOrder());
        postJson(delivery(c.deliveryId()) + "/pick-up", shipper.token(), null).andExpect(status().isOk());

        postJson(delivery(c.deliveryId()) + "/return", shipper.token(), Map.of("reason", ""))
                .andExpect(status().isBadRequest());
        assertThat(orderStatus(staff, c.order())).isEqualTo("SHIPPING");

        assertThat(stock(staff, c.order())).containsExactly(4, 0);
        postJson(delivery(c.deliveryId()) + "/return", shipper.token(), Map.of("reason", "Sách bị rách bìa"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETURNED"));
        assertThat(orderStatus(staff, c.order())).isEqualTo("RETURNED");
        assertThat(stock(staff, c.order())).as("khách trả thì nhập lại kho").containsExactly(5, 0);
        awaitPayment(staff, c.paymentId(), "VOIDED");
        postJson("/api/staff/payments/" + c.paymentId() + "/remit", staff.token(), null)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void staff_marks_failed_while_shipping_then_delivery_failed_and_cash_voided() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var c = confirm(staff, shipper, placeOrder());
        postJson(delivery(c.deliveryId()) + "/pick-up", shipper.token(), null).andExpect(status().isOk());

        postJson("/api/staff/orders/" + c.order().id() + "/fail", staff.token(),
                Map.of("reason", "Không liên lạc được người nhận")).andExpect(status().isOk());

        await().atMost(WAIT).pollInterval(Duration.ofMillis(100)).untilAsserted(() ->
                getJson(delivery(c.deliveryId()), shipper.token()).andExpect(jsonPath("$.status").value("FAILED")));
        awaitPayment(staff, c.paymentId(), "VOIDED");
        assertThat(stock(staff, c.order())).as("giao thất bại thì nhập lại kho").containsExactly(5, 0);
        postJson(delivery(c.deliveryId()) + "/deliver", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void staff_cancel_after_confirm_cancels_delivery_voids_cash_and_blocks_pick_up() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var c = confirm(staff, shipper, placeOrder());

        postJson("/api/staff/orders/" + c.order().id() + "/cancel", staff.token(), Map.of("reason", "Khách gọi điện hủy"))
                .andExpect(status().isOk());

        await().atMost(WAIT).pollInterval(Duration.ofMillis(100)).untilAsserted(() ->
                getJson(delivery(c.deliveryId()), shipper.token()).andExpect(jsonPath("$.status").value("CANCELLED")));
        awaitPayment(staff, c.paymentId(), "VOIDED");
        postJson(delivery(c.deliveryId()) + "/pick-up", shipper.token(), null)
                .andExpect(status().isUnprocessableEntity());
        assertThat(orderStatus(staff, c.order())).isEqualTo("CANCELLED");
        assertThat(stock(staff, c.order())).as("hủy trước khi xuất thì nhả phần đang giữ").containsExactly(5, 0);
    }

    @Test
    void another_shipper_cannot_see_or_act_on_the_delivery() throws Exception {
        var staff = newUser("SALES_STAFF");
        var owner = newUser("SHIPPER");
        var stranger = newUser("SHIPPER");
        var c = confirm(staff, owner, placeOrder());

        getJson(delivery(c.deliveryId()), stranger.token()).andExpect(status().isNotFound());
        postJson(delivery(c.deliveryId()) + "/pick-up", stranger.token(), null).andExpect(status().isNotFound());
        postJson(delivery(c.deliveryId()) + "/deliver", stranger.token(), null).andExpect(status().isNotFound());
        assertThat(orderStatus(staff, c.order())).isEqualTo("CONFIRMED");
        assertThat(payment(staff, c.paymentId()).get("status").asText()).isEqualTo("PENDING");
    }
}
