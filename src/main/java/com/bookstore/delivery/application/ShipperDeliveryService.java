package com.bookstore.delivery.application;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;
import com.bookstore.delivery.domain.DeliveryRepository;
import com.bookstore.ordering.OrderFulfillmentPort;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Thao tác của shipper trên chuyến giao được giao cho mình. Mỗi thao tác cập nhật {@link Delivery} rồi gọi
 * {@link OrderFulfillmentPort} trong <b>cùng giao dịch</b>: đơn hàng, chuyến giao và tồn kho cùng commit hoặc cùng
 * rollback. Ordering từ chối (đơn đã bị NVBH hủy, sai shipper...) thì lỗi lan ra và không có gì thay đổi.
 */
@Service
public class ShipperDeliveryService {
    private final DeliveryRepository deliveries;
    private final OrderFulfillmentPort fulfillment;
    private final Clock clock;

    public ShipperDeliveryService(DeliveryRepository deliveries, OrderFulfillmentPort fulfillment, Clock clock) {
        this.deliveries = deliveries;
        this.fulfillment = fulfillment;
        this.clock = clock;
    }

    /** Nhận hàng đi giao: chuyến giao IN_TRANSIT, đơn SHIPPING (kho chốt xuất). */
    @Transactional
    public void pickUp(UUID deliveryId, UUID shipperId) {
        var delivery = load(deliveryId, shipperId);
        delivery.pickUp(shipperId, clock.instant());
        deliveries.save(delivery);
        fulfillment.markShipping(delivery.orderId(), shipperId);
    }

    /** Giao xong, đã thu tiền: chuyến giao DELIVERED, đơn DELIVERED (payment ghi nhận tiền COLLECTED). */
    @Transactional
    public void complete(UUID deliveryId, UUID shipperId) {
        var delivery = load(deliveryId, shipperId);
        delivery.complete(shipperId, clock.instant());
        deliveries.save(delivery);
        fulfillment.markDelivered(delivery.orderId(), shipperId);
    }

    /** Khách không hài lòng, trả hàng (bắt buộc lý do): chuyến giao RETURNED, đơn RETURNED (kho nhập lại). */
    @Transactional
    public void returnByCustomer(UUID deliveryId, UUID shipperId, String reason) {
        var delivery = load(deliveryId, shipperId);
        delivery.returnByCustomer(shipperId, reason, clock.instant());
        deliveries.save(delivery);
        fulfillment.markReturned(delivery.orderId(), shipperId, delivery.reason());
    }

    /** Không có hoặc không phải của shipper này: cùng một lỗi 404. */
    private Delivery load(UUID deliveryId, UUID shipperId) {
        return deliveries.findById(new DeliveryId(deliveryId))
                .filter(d -> d.isAssignedTo(shipperId))
                .orElseThrow(() -> new DomainException("DELIVERY_NOT_FOUND", "Không tìm thấy chuyến giao"));
    }
}
