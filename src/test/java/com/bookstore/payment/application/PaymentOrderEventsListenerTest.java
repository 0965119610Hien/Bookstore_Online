package com.bookstore.payment.application;

import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderDelivered;
import com.bookstore.ordering.OrderFailed;
import com.bookstore.ordering.OrderReturned;
import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentMethod;
import com.bookstore.payment.domain.CashStatus;
import com.bookstore.payment.domain.PaymentMethodType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentOrderEventsListenerTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");
    static final String ORDER_NO = "DH261204000007";

    final InMemoryCashPayments payments = new InMemoryCashPayments();
    final PaymentOrderEventsListener listener = new PaymentOrderEventsListener(payments,
            new PaymentMethodRegistry(List.of(new CashPaymentMethod())));

    final UUID orderId = UUID.randomUUID();
    final UUID shipper = UUID.randomUUID();

    OrderConfirmed confirmed() {
        return new OrderConfirmed(orderId, ORDER_NO, UUID.randomUUID(), shipper, "Nguyễn Văn A", "0905123456",
                "12 Lê Duẩn, Đà Nẵng", 260_000, T0);
    }

    OrderDelivered delivered() {
        return new OrderDelivered(orderId, ORDER_NO, shipper, 260_000, T0.plusSeconds(3600));
    }

    CashPayment current() {
        return payments.findByOrderId(orderId).orElseThrow();
    }

    @Test
    void order_confirmed_opens_pending_cash_payment_for_order_total() {
        listener.on(confirmed());

        assertThat(payments.byId).hasSize(1);
        var p = current();
        assertThat(p.status()).isEqualTo(CashStatus.PENDING);
        assertThat(p.orderNo()).isEqualTo(ORDER_NO);
        assertThat(p.amount()).isEqualTo(260_000);
        assertThat(p.method()).isEqualTo(PaymentMethodType.CASH);
        assertThat(p.createdAt()).isEqualTo(T0);
    }

    @Test
    void replayed_order_confirmed_opens_only_one_payment() {
        listener.on(confirmed());
        listener.on(confirmed());
        assertThat(payments.byId).hasSize(1);
        assertThat(payments.saves).isEqualTo(1);
    }

    @Test
    void order_delivered_marks_collected_by_shipper_and_is_idempotent() {
        listener.on(confirmed());
        listener.on(delivered());
        listener.on(delivered());

        var p = current();
        assertThat(p.status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(p.collectedBy()).isEqualTo(shipper);
        assertThat(p.collectedAt()).isEqualTo(T0.plusSeconds(3600));
        assertThat(payments.saves).isEqualTo(2); // mở + thu, lần phát lại không lưu
    }

    /** OrderConfirmed chưa xử lý xong (đang chờ chạy lại) mà đơn đã giao: vẫn ghi nhận tiền shipper đang giữ. */
    @Test
    void order_delivered_before_confirmed_opens_and_collects_then_confirmed_is_skipped() {
        listener.on(delivered());

        var p = current();
        assertThat(p.status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(p.amount()).isEqualTo(260_000);
        assertThat(p.collectedBy()).isEqualTo(shipper);

        listener.on(confirmed());
        assertThat(payments.byId).hasSize(1);
        assertThat(current().status()).isEqualTo(CashStatus.COLLECTED);
    }

    @Test
    void cancel_of_confirmed_order_voids_payment_and_is_idempotent() {
        listener.on(confirmed());
        var cancelled = new OrderCancelled(orderId, ORDER_NO, "CONFIRMED", "Khách gọi điện hủy", T0.plusSeconds(60));
        listener.on(cancelled);
        listener.on(cancelled);

        assertThat(current().status()).isEqualTo(CashStatus.VOIDED);
        assertThat(current().voidedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(payments.saves).isEqualTo(2);
    }

    @Test
    void cancel_of_pending_order_is_ignored() {
        listener.on(new OrderCancelled(orderId, ORDER_NO, "PENDING", "Đặt nhầm", T0));
        assertThat(payments.byId).isEmpty();
    }

    @Test
    void returned_order_voids_payment() {
        listener.on(confirmed());
        listener.on(new OrderReturned(orderId, ORDER_NO, shipper, "Sách bị rách bìa", T0.plusSeconds(60)));
        assertThat(current().status()).isEqualTo(CashStatus.VOIDED);
    }

    @Test
    void failed_order_voids_payment() {
        listener.on(confirmed());
        listener.on(new OrderFailed(orderId, ORDER_NO, "Không liên lạc được người nhận", T0.plusSeconds(60)));
        assertThat(current().status()).isEqualTo(CashStatus.VOIDED);
        assertThat(current().voidedAt()).isEqualTo(T0.plusSeconds(60));
    }

    @Test
    void void_events_without_payment_do_not_throw() {
        listener.on(new OrderCancelled(orderId, ORDER_NO, "CONFIRMED", "Hủy", T0));
        listener.on(new OrderReturned(orderId, ORDER_NO, shipper, "Trả", T0));
        listener.on(new OrderFailed(orderId, ORDER_NO, "Thất bại", T0));
        assertThat(payments.byId).isEmpty();
    }

    /** Lệch trạng thái (tiền đã thu mà lại có sự kiện hủy): chỉ ghi cảnh báo, không ném lỗi, không lưu. */
    @Test
    void void_event_on_collected_payment_is_logged_not_thrown() {
        listener.on(confirmed());
        listener.on(delivered());
        payments.saves = 0;

        listener.on(new OrderFailed(orderId, ORDER_NO, "Thất bại", T0.plusSeconds(7200)));

        assertThat(current().status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(payments.saves).isZero();
    }

    @Test
    void delivered_with_amount_different_from_payment_is_logged_not_thrown() {
        listener.on(confirmed());
        payments.saves = 0;

        listener.on(new OrderDelivered(orderId, ORDER_NO, shipper, 1, T0.plusSeconds(60)));

        assertThat(current().status()).isEqualTo(CashStatus.PENDING);
        assertThat(payments.saves).isZero();
    }
}
