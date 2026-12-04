package com.bookstore.payment;

import com.bookstore.codsupport.CodIntegrationTestBase;
import com.bookstore.ordering.OrderFulfillmentPort;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cả ứng dụng trên PostgreSQL thật, JWT thật, ordering thật (catalog, inventory vẫn là cổng giả của profile test).
 * Bước giao hàng của shipper đi qua {@link OrderFulfillmentPort} (cổng công khai mà delivery gọi), để test payment
 * độc lập với module delivery: payment chỉ nghe sự kiện {@code Order*}.
 */
class PaymentApiIntegrationTest extends CodIntegrationTestBase {

    @Autowired OrderFulfillmentPort fulfillment;

    /** NVBH xác nhận đơn cho shipper; đợi listener mở khoản thu. Trả id khoản thu. */
    UUID confirm(User staff, User shipper, PlacedOrder order) throws Exception {
        postJson("/api/staff/orders/" + order.id() + "/confirm", staff.token(), Map.of("shipperId", shipper.id()))
                .andExpect(status().isOk());
        var payment = await().atMost(WAIT).pollInterval(Duration.ofMillis(100))
                .until(() -> paymentOf(staff, order), p -> p != null);
        return UUID.fromString(payment.get("id").asText());
    }

    JsonNode paymentOf(User staff, PlacedOrder order) throws Exception {
        var page = bodyOf(getJson("/api/staff/payments?q=" + order.orderNo(), staff.token())
                .andExpect(status().isOk()));
        for (JsonNode row : page.get("content")) {
            if (row.get("orderId").asText().equals(order.id().toString())) {
                return row;
            }
        }
        return null;
    }

    void awaitStatus(User staff, UUID paymentId, String expected) {
        await().atMost(WAIT).pollInterval(Duration.ofMillis(100)).untilAsserted(() ->
                getJson("/api/staff/payments/" + paymentId, staff.token())
                        .andExpect(jsonPath("$.status").value(expected)));
    }

    /** Shipper nhận hàng và giao xong (như delivery gọi), đợi khoản thu sang COLLECTED. */
    void deliver(User staff, User shipper, PlacedOrder order, UUID paymentId) {
        fulfillment.markShipping(order.id(), shipper.id());
        fulfillment.markDelivered(order.id(), shipper.id());
        awaitStatus(staff, paymentId, "COLLECTED");
    }

    JsonNode outstandingOf(User staff, User shipper) throws Exception {
        for (JsonNode row : bodyOf(getJson("/api/staff/payments/outstanding", staff.token())
                .andExpect(status().isOk()))) {
            if (row.get("shipperId").asText().equals(shipper.id().toString())) {
                return row;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- kịch bản

    @Test
    void cod_money_goes_pending_collected_remitted_with_audit() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var order = placeOrder();

        var paymentId = confirm(staff, shipper, order);
        getJson("/api/staff/payments/" + paymentId, staff.token())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(order.id().toString()))
                .andExpect(jsonPath("$.orderNo").value(order.orderNo()))
                .andExpect(jsonPath("$.amount").value(order.total()))
                .andExpect(jsonPath("$.method").value("CASH"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.collectedBy").isEmpty());
        postJson("/api/staff/payments/" + paymentId + "/remit", staff.token(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_INVALID_TRANSITION"));

        deliver(staff, shipper, order, paymentId);
        getJson("/api/staff/payments/" + paymentId, staff.token())
                .andExpect(jsonPath("$.collectedBy").value(shipper.id().toString()))
                .andExpect(jsonPath("$.collectedAt").isNotEmpty());
        var held = outstandingOf(staff, shipper);
        assertThat(held).isNotNull();
        assertThat(held.get("count").asLong()).isEqualTo(1);
        assertThat(held.get("amount").asLong()).isEqualTo(order.total());
        getJson("/api/staff/payments?status=COLLECTED&shipperId=" + shipper.id(), staff.token())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(paymentId.toString()));

        postJson("/api/staff/payments/" + paymentId + "/remit", staff.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMITTED"))
                .andExpect(jsonPath("$.remittedTo").value(staff.id().toString()))
                .andExpect(jsonPath("$.remittedAt").isNotEmpty());
        assertThat(outstandingOf(staff, shipper)).isNull();
        assertThat(jdbc.queryForObject("""
                select count(*) from shared.audit_logs
                where action = 'CASH_REMITTED' and entity = 'CashPayment' and entity_id = ? and actor_id = ?""",
                Long.class, paymentId.toString(), staff.id())).isEqualTo(1);

        // xác nhận lần nữa (vd tab khác) bị từ chối, người nhận tiền giữ nguyên
        postJson("/api/staff/payments/" + paymentId + "/remit", newUser("ADMIN").token(), null)
                .andExpect(status().isUnprocessableEntity());
        getJson("/api/staff/payments/" + paymentId, staff.token())
                .andExpect(jsonPath("$.remittedTo").value(staff.id().toString()));
    }

    @Test
    void admin_remits_all_cash_of_a_shipper_in_one_batch() throws Exception {
        var staff = newUser("SALES_STAFF");
        var admin = newUser("ADMIN");
        var shipper = newUser("SHIPPER");
        var first = placeOrder();
        var second = placeOrder();
        var p1 = confirm(staff, shipper, first);
        var p2 = confirm(staff, shipper, second);
        deliver(staff, shipper, first, p1);
        deliver(staff, shipper, second, p2);
        var both = first.total() + second.total();
        assertThat(outstandingOf(staff, shipper).get("amount").asLong()).isEqualTo(both);

        postJson("/api/staff/payments/remit", admin.token(), Map.of("paymentIds", List.of(p1, p2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.amount").value(both));

        getJson("/api/staff/payments?status=REMITTED&shipperId=" + shipper.id(), staff.token())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].remittedTo").value(admin.id().toString()));
        assertThat(outstandingOf(staff, shipper)).isNull();
    }

    @Test
    void batch_with_a_payment_not_yet_collected_changes_nothing() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var deliveredOrder = placeOrder();
        var waitingOrder = placeOrder();
        var collected = confirm(staff, shipper, deliveredOrder);
        var pending = confirm(staff, shipper, waitingOrder);
        deliver(staff, shipper, deliveredOrder, collected);

        postJson("/api/staff/payments/remit", staff.token(), Map.of("paymentIds", List.of(collected, pending)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_INVALID_TRANSITION"));
        postJson("/api/staff/payments/remit", staff.token(), Map.of("paymentIds", List.of()))
                .andExpect(status().isBadRequest());

        getJson("/api/staff/payments/" + collected, staff.token()).andExpect(jsonPath("$.status").value("COLLECTED"));
        getJson("/api/staff/payments/" + pending, staff.token()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void cancel_after_confirm_voids_payment() throws Exception {
        var staff = newUser("SALES_STAFF");
        var order = placeOrder();
        var paymentId = confirm(staff, newUser("SHIPPER"), order);

        postJson("/api/staff/orders/" + order.id() + "/cancel", staff.token(), Map.of("reason", "Khách gọi điện hủy"))
                .andExpect(status().isOk());

        awaitStatus(staff, paymentId, "VOIDED");
        getJson("/api/staff/payments/" + paymentId, staff.token()).andExpect(jsonPath("$.voidedAt").isNotEmpty());
    }

    @Test
    void customer_return_voids_payment() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var order = placeOrder();
        var paymentId = confirm(staff, shipper, order);

        fulfillment.markShipping(order.id(), shipper.id());
        fulfillment.markReturned(order.id(), shipper.id(), "Sách bị rách bìa");

        awaitStatus(staff, paymentId, "VOIDED");
        assertThat(outstandingOf(staff, shipper)).isNull();
    }

    @Test
    void staff_fail_while_shipping_voids_payment() throws Exception {
        var staff = newUser("SALES_STAFF");
        var shipper = newUser("SHIPPER");
        var order = placeOrder();
        var paymentId = confirm(staff, shipper, order);
        fulfillment.markShipping(order.id(), shipper.id());

        postJson("/api/staff/orders/" + order.id() + "/fail", staff.token(),
                Map.of("reason", "Không liên lạc được người nhận")).andExpect(status().isOk());

        awaitStatus(staff, paymentId, "VOIDED");
    }

    @Test
    void only_sales_staff_and_admin_can_use_payment_api() throws Exception {
        getJson("/api/staff/payments", accessTokenFor("SHIPPER")).andExpect(status().isForbidden());
        getJson("/api/staff/payments", accessTokenFor("CUSTOMER")).andExpect(status().isForbidden());
        getJson("/api/staff/payments/outstanding", accessTokenFor("SHIPPER")).andExpect(status().isForbidden());
        getJson("/api/staff/payments", null).andExpect(status().isUnauthorized());
        getJson("/api/staff/payments", accessTokenFor("ADMIN")).andExpect(status().isOk());
        getJson("/api/staff/payments", accessTokenFor("SALES_STAFF")).andExpect(status().isOk());
    }
}
