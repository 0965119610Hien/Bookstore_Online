package com.bookstore.ordering.application;

import com.bookstore.inventory.StockReservationPort;
import com.bookstore.ordering.OrderFulfillmentPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/** Cài đặt {@link OrderFulfillmentPort} cho delivery. Chạy trong giao dịch của delivery nếu có. */
@Service
class OrderFulfillmentService implements OrderFulfillmentPort {
    private final OrderLoader loader;
    private final StockReservationPort stock;
    private final Clock clock;

    OrderFulfillmentService(OrderLoader loader, StockReservationPort stock, Clock clock) {
        this.loader = loader;
        this.stock = stock;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void markShipping(UUID orderId, UUID shipperId) {
        var order = loader.load(orderId);
        order.markShipping(shipperId, clock.instant());
        stock.commit(orderId);
        loader.saveAndPublish(order);
    }

    @Override
    @Transactional
    public void markDelivered(UUID orderId, UUID shipperId) {
        var order = loader.load(orderId);
        order.markDelivered(shipperId, clock.instant());
        loader.saveAndPublish(order);
    }

    @Override
    @Transactional
    public void markReturned(UUID orderId, UUID shipperId, String reason) {
        var order = loader.load(orderId);
        order.markReturned(shipperId, reason, clock.instant());
        stock.restock(orderId);
        loader.saveAndPublish(order);
    }
}
