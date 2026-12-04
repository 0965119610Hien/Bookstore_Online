package com.bookstore.delivery.application;

import com.bookstore.delivery.domain.DeliveryStatus;
import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderFailed;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryOrderEventsListenerTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    final DeliveryDoubles.Deliveries deliveries = new DeliveryDoubles.Deliveries();
    final DeliveryOrderEventsListener listener = new DeliveryOrderEventsListener(deliveries);

    final UUID orderId = UUID.randomUUID();
    final UUID shipper = UUID.randomUUID();

    OrderConfirmed confirmed() {
        return new OrderConfirmed(orderId, "DH261204000007", UUID.randomUUID(), shipper, "Nguyễn Văn A",
                "0905123456", "12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng", 260_000, T0);
    }

    @Test
    void order_confirmed_creates_awaiting_pickup_delivery_from_event_snapshot() {
        listener.on(confirmed());

        assertThat(deliveries.byId).hasSize(1);
        var d = deliveries.findByOrderId(orderId).orElseThrow();
        assertThat(d.status()).isEqualTo(DeliveryStatus.AWAITING_PICKUP);
        assertThat(d.orderNo()).isEqualTo("DH261204000007");
        assertThat(d.shipperId()).isEqualTo(shipper);
        assertThat(d.receiverName()).isEqualTo("Nguyễn Văn A");
        assertThat(d.receiverPhone()).isEqualTo("0905123456");
        assertThat(d.address()).isEqualTo("12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng");
        assertThat(d.codAmount()).isEqualTo(260_000);
        assertThat(d.assignedAt()).isEqualTo(T0);
    }

    @Test
    void replayed_order_confirmed_creates_only_one_delivery() {
        listener.on(confirmed());
        listener.on(confirmed());
        assertThat(deliveries.byId).hasSize(1);
        assertThat(deliveries.saves).isEqualTo(1);
    }

    @Test
    void cancel_of_confirmed_order_closes_delivery_and_is_idempotent() {
        listener.on(confirmed());
        var cancelled = new OrderCancelled(orderId, "DH261204000007", "CONFIRMED", "Khách gọi điện hủy", T0.plusSeconds(60));

        listener.on(cancelled);
        listener.on(cancelled);

        var d = deliveries.findByOrderId(orderId).orElseThrow();
        assertThat(d.status()).isEqualTo(DeliveryStatus.CANCELLED);
        assertThat(d.reason()).isEqualTo("Khách gọi điện hủy");
        assertThat(d.closedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(deliveries.saves).isEqualTo(2); // tạo + hủy, lần phát lại không lưu
    }

    @Test
    void cancel_of_pending_order_is_ignored() {
        listener.on(new OrderCancelled(orderId, "DH1", "PENDING", "Đặt nhầm", T0));
        assertThat(deliveries.byId).isEmpty();
    }

    @Test
    void cancel_without_delivery_does_not_throw() {
        listener.on(new OrderCancelled(orderId, "DH1", "CONFIRMED", "Hủy", T0));
        assertThat(deliveries.byId).isEmpty();
    }

    @Test
    void order_failed_closes_in_transit_delivery() {
        listener.on(confirmed());
        var d = deliveries.findByOrderId(orderId).orElseThrow();
        d.pickUp(shipper, T0.plusSeconds(60));
        deliveries.save(d);

        listener.on(new OrderFailed(orderId, "DH261204000007", "Không liên lạc được người nhận", T0.plusSeconds(120)));

        var failed = deliveries.findByOrderId(orderId).orElseThrow();
        assertThat(failed.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(failed.reason()).isEqualTo("Không liên lạc được người nhận");
        assertThat(failed.closedAt()).isEqualTo(T0.plusSeconds(120));
    }

    /** Lệch trạng thái (chuyến giao chưa nhận hàng) thì chỉ ghi cảnh báo, không ném lỗi, không lưu. */
    @Test
    void order_failed_on_unexpected_state_is_logged_not_thrown() {
        listener.on(confirmed());
        deliveries.saves = 0;

        listener.on(new OrderFailed(orderId, "DH261204000007", "Thất bại", T0.plusSeconds(60)));

        assertThat(deliveries.findByOrderId(orderId).orElseThrow().status()).isEqualTo(DeliveryStatus.AWAITING_PICKUP);
        assertThat(deliveries.saves).isZero();
    }

    @Test
    void order_failed_without_delivery_does_not_throw() {
        listener.on(new OrderFailed(orderId, "DH1", "Thất bại", T0));
        assertThat(deliveries.byId).isEmpty();
    }
}
