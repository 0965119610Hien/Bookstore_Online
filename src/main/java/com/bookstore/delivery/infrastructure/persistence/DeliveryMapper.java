package com.bookstore.delivery.infrastructure.persistence;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;

/** Chép qua lại giữa domain {@link Delivery} và entity JPA. */
final class DeliveryMapper {
    private DeliveryMapper() {
    }

    static Delivery toDomain(DeliveryJpaEntity e) {
        return Delivery.restore(new DeliveryId(e.id), e.orderId, e.orderNo, e.shipperId, e.status, e.receiverName,
                e.receiverPhone, e.address, e.codAmount, e.reason, e.assignedAt, e.pickedUpAt, e.deliveredAt,
                e.closedAt, e.version);
    }

    static DeliveryJpaEntity toEntity(Delivery d) {
        var e = new DeliveryJpaEntity();
        e.id = d.id().value();
        e.orderId = d.orderId();
        e.orderNo = d.orderNo();
        e.shipperId = d.shipperId();
        e.status = d.status();
        e.receiverName = d.receiverName();
        e.receiverPhone = d.receiverPhone();
        e.address = d.address();
        e.codAmount = d.codAmount();
        e.reason = d.reason();
        e.assignedAt = d.assignedAt();
        e.pickedUpAt = d.pickedUpAt();
        e.deliveredAt = d.deliveredAt();
        e.closedAt = d.closedAt();
        e.version = d.version(); // giữ version để optimistic lock hoạt động
        return e;
    }
}
