package com.bookstore.ordering.application;

import com.bookstore.ordering.domain.order.Order;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderRepository;
import com.bookstore.shared.domain.DomainException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Bước chung của các use case trên đơn: load (404 nếu không có), lưu rồi phát sự kiện. */
@Component
class OrderLoader {
    private final OrderRepository orders;
    private final ApplicationEventPublisher events;

    OrderLoader(OrderRepository orders, ApplicationEventPublisher events) {
        this.orders = orders;
        this.events = events;
    }

    Order load(UUID orderId) {
        return orders.findById(new OrderId(orderId))
                .orElseThrow(() -> new DomainException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng"));
    }

    /** Luôn lưu trước rồi mới phát sự kiện, trong cùng giao dịch. */
    void saveAndPublish(Order order) {
        orders.save(order);
        order.pullEvents().forEach(events::publishEvent);
    }
}
