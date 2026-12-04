package com.bookstore.delivery.application;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryRepository;
import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderFailed;
import com.bookstore.shared.domain.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.function.BooleanSupplier;

/**
 * Nghe sự kiện của ordering để mở và đóng chuyến giao. Chạy sau khi giao dịch của ordering commit, trong giao dịch
 * riêng; sự kiện có thể được phát lại (Event Publication Registry) nên mọi bước đều idempotent.
 * <p>
 * Không nghe {@code OrderRejected}: đơn bị từ chối khi còn PENDING nên chưa có chuyến giao.
 */
@Component
public class DeliveryOrderEventsListener {
    private static final Logger log = LoggerFactory.getLogger(DeliveryOrderEventsListener.class);

    private final DeliveryRepository deliveries;

    public DeliveryOrderEventsListener(DeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    /** NVBH xác nhận đơn và chọn shipper: tạo chuyến giao AWAITING_PICKUP. */
    @ApplicationModuleListener
    public void on(OrderConfirmed event) {
        if (deliveries.findByOrderId(event.orderId()).isPresent()) {
            return;
        }
        deliveries.save(Delivery.assign(deliveries.nextId(), event.orderId(), event.orderNo(), event.shipperId(),
                event.receiverName(), event.receiverPhone(), event.shippingAddress(), event.codAmount(),
                event.occurredAt()));
    }

    /** NVBH hủy đơn đã xác nhận: chuyến giao → CANCELLED. Hủy khi còn PENDING thì chưa có chuyến giao. */
    @ApplicationModuleListener
    public void on(OrderCancelled event) {
        if (!event.wasConfirmed()) {
            return;
        }
        deliveries.findByOrderId(event.orderId()).ifPresentOrElse(
                delivery -> close(delivery, () -> delivery.cancel(event.reason(), event.occurredAt()), event.orderNo()),
                () -> log.warn("Đơn {} bị hủy nhưng chưa có chuyến giao, bỏ qua", event.orderNo()));
    }

    /** NVBH đánh dấu giao thất bại: chuyến giao → FAILED. */
    @ApplicationModuleListener
    public void on(OrderFailed event) {
        deliveries.findByOrderId(event.orderId()).ifPresentOrElse(
                delivery -> close(delivery, () -> delivery.fail(event.reason(), event.occurredAt()), event.orderNo()),
                () -> log.warn("Đơn {} giao thất bại nhưng không có chuyến giao, bỏ qua", event.orderNo()));
    }

    /**
     * Đơn hàng là nguồn sự thật: nếu chuyến giao không chuyển được (lệch trạng thái), ghi cảnh báo thay vì ném lỗi,
     * vì phát lại sự kiện cũng không sửa được.
     */
    private void close(Delivery delivery, BooleanSupplier transition, String orderNo) {
        try {
            if (transition.getAsBoolean()) {
                deliveries.save(delivery);
            }
        } catch (DomainException ex) {
            log.warn("Không đóng được chuyến giao của đơn {}: {}", orderNo, ex.getMessage());
        }
    }
}
