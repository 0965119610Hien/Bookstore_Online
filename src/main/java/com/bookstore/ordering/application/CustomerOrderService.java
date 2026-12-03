package com.bookstore.ordering.application;

import com.bookstore.inventory.StockReservationPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/** Thao tác của khách trên đơn của mình. */
@Service
public class CustomerOrderService {
    private final OrderLoader loader;
    private final StockReservationPort stock;
    private final Clock clock;

    public CustomerOrderService(OrderLoader loader, StockReservationPort stock, Clock clock) {
        this.loader = loader;
        this.stock = stock;
        this.clock = clock;
    }

    /** Hủy khi còn PENDING, bắt buộc lý do. Đơn của người khác thì báo không tìm thấy. */
    @Transactional
    public void cancel(UUID orderId, UUID customerId, String reason) {
        var order = loader.load(orderId);
        order.cancelByCustomer(customerId, reason, clock.instant());
        stock.release(orderId);
        loader.saveAndPublish(order);
    }
}
