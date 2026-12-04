package com.bookstore.payment.application;

import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderDelivered;
import com.bookstore.ordering.OrderFailed;
import com.bookstore.ordering.OrderReturned;
import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentRepository;
import com.bookstore.shared.domain.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Nghe sự kiện của ordering để mở, ghi nhận thu và hủy khoản thu COD. Chạy sau khi giao dịch của ordering commit,
 * trong giao dịch riêng; sự kiện có thể được phát lại (Event Publication Registry) nên mọi bước đều idempotent.
 * <p>
 * Không nghe {@code OrderRejected}: đơn bị từ chối khi còn PENDING nên chưa có khoản thu.
 */
@Component
public class PaymentOrderEventsListener {
    private static final Logger log = LoggerFactory.getLogger(PaymentOrderEventsListener.class);

    private final CashPaymentRepository payments;
    private final PaymentMethodRegistry methods;

    public PaymentOrderEventsListener(CashPaymentRepository payments, PaymentMethodRegistry methods) {
        this.payments = payments;
        this.methods = methods;
    }

    /** NVBH xác nhận đơn: mở khoản thu PENDING, số tiền = tổng đơn. */
    @ApplicationModuleListener
    public void on(OrderConfirmed event) {
        if (payments.findByOrderId(event.orderId()).isPresent()) {
            return;
        }
        payments.save(open(event.orderId(), event.orderNo(), event.codAmount(), event.occurredAt()));
    }

    /**
     * Shipper giao xong: khoản thu → COLLECTED, shipper đang giữ tiền. Nếu {@code OrderConfirmed} chưa được xử lý
     * (listener đó lỗi và chờ chạy lại) thì mở khoản thu ngay tại đây, để tiền shipper đã thu không bị mất dấu.
     */
    @ApplicationModuleListener
    public void on(OrderDelivered event) {
        var payment = payments.findByOrderId(event.orderId()).orElseGet(() -> {
            log.warn("Đơn {} đã giao nhưng chưa có khoản thu, mở khoản thu từ sự kiện giao hàng", event.orderNo());
            return open(event.orderId(), event.orderNo(), event.codAmount(), event.occurredAt());
        });
        if (!methods.of(payment.method()).collectsOnDelivery()) {
            return;
        }
        apply(payment, () -> payment.collect(event.shipperId(), event.codAmount(), event.occurredAt()),
                event.orderNo());
    }

    /** NVBH hủy đơn đã xác nhận: khoản thu → VOIDED. Hủy khi còn PENDING thì chưa có khoản thu. */
    @ApplicationModuleListener
    public void on(OrderCancelled event) {
        if (event.wasConfirmed()) {
            voidPayment(event.orderId(), event.orderNo(), event.occurredAt());
        }
    }

    /** Khách trả hàng: không thu tiền, khoản thu → VOIDED. */
    @ApplicationModuleListener
    public void on(OrderReturned event) {
        voidPayment(event.orderId(), event.orderNo(), event.occurredAt());
    }

    /** NVBH đánh dấu giao thất bại: không thu tiền, khoản thu → VOIDED. */
    @ApplicationModuleListener
    public void on(OrderFailed event) {
        voidPayment(event.orderId(), event.orderNo(), event.occurredAt());
    }

    private CashPayment open(UUID orderId, String orderNo, long orderTotal, Instant now) {
        var method = methods.forNewOrder();
        return CashPayment.open(payments.nextId(), orderId, orderNo, method.amountDue(orderTotal), method.type(), now);
    }

    private void voidPayment(UUID orderId, String orderNo, Instant now) {
        payments.findByOrderId(orderId).ifPresentOrElse(
                payment -> apply(payment, () -> payment.voidPayment(now), orderNo),
                () -> log.warn("Đơn {} không còn thu tiền nhưng chưa có khoản thu, bỏ qua", orderNo));
    }

    /**
     * Đơn hàng là nguồn sự thật: nếu khoản thu không chuyển được (lệch trạng thái), ghi cảnh báo thay vì ném lỗi,
     * vì phát lại sự kiện cũng không sửa được.
     */
    private void apply(CashPayment payment, BooleanSupplier transition, String orderNo) {
        try {
            if (transition.getAsBoolean()) {
                payments.save(payment);
            }
        } catch (DomainException ex) {
            log.warn("Không cập nhật được khoản thu của đơn {}: {}", orderNo, ex.getMessage());
        }
    }
}
