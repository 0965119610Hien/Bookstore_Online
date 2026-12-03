package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.order.Order;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderLine;
import com.bookstore.ordering.domain.order.OrderNumber;
import com.bookstore.ordering.domain.order.ShippingAddress;
import com.bookstore.ordering.domain.order.StatusChange;

/** Order (domain) ⇄ OrderJpaEntity, kể cả dòng đơn và lịch sử. */
final class OrderMapper {
    private OrderMapper() {
    }

    static Order toDomain(OrderJpaEntity e) {
        var lines = e.items.stream()
                .map(i -> OrderLine.restore(i.id, i.bookId, i.titleSnapshot, i.unitPrice, i.quantity))
                .toList();
        var history = e.history.stream()
                .map(h -> new StatusChange(h.id, h.fromStatus, h.toStatus, h.actorId, h.actorRole, h.reason, h.createdAt))
                .toList();
        return Order.restore(new OrderId(e.id), new OrderNumber(e.orderNo), e.customerId, e.status, e.paymentMethod,
                new ShippingAddress(e.receiverName, e.receiverPhone, e.shippingAddress), lines, e.subtotal,
                e.shippingFee, e.note, e.reason, e.handledBy, e.shipperId, e.placedAt, e.confirmedAt,
                e.deliveredAt, history, e.version);
    }

    static OrderJpaEntity toEntity(Order o) {
        var e = new OrderJpaEntity(o.id().value());
        e.orderNo = o.orderNo().value();
        e.customerId = o.customerId();
        e.status = o.status();
        e.paymentMethod = o.paymentMethod();
        e.receiverName = o.shippingAddress().receiverName();
        e.receiverPhone = o.shippingAddress().receiverPhone();
        e.shippingAddress = o.shippingAddress().fullAddress();
        e.subtotal = o.subtotal();
        e.shippingFee = o.shippingFee();
        e.total = o.total();
        e.note = o.note();
        e.reason = o.reason();
        e.handledBy = o.handledBy();
        e.shipperId = o.shipperId();
        e.placedAt = o.placedAt();
        e.confirmedAt = o.confirmedAt();
        e.deliveredAt = o.deliveredAt();
        e.version = o.version(); // giữ version để optimistic lock hoạt động
        for (var line : o.lines()) {
            var item = new OrderItemJpaEntity();
            item.id = line.id();
            item.order = e;
            item.bookId = line.bookId();
            item.titleSnapshot = line.titleSnapshot();
            item.unitPrice = line.unitPrice();
            item.quantity = line.quantity();
            item.lineTotal = line.lineTotal();
            e.items.add(item);
        }
        for (var change : o.history()) {
            var h = new OrderStatusHistoryJpaEntity();
            h.id = change.id();
            h.order = e;
            h.fromStatus = change.from();
            h.toStatus = change.to();
            h.actorId = change.actorId();
            h.actorRole = change.actorRole();
            h.reason = change.reason();
            h.createdAt = change.at();
            e.history.add(h);
        }
        return e;
    }
}
