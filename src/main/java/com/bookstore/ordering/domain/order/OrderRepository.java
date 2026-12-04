package com.bookstore.ordering.domain.order;

import java.util.Optional;

public interface OrderRepository {
    Optional<Order> findById(OrderId id);

    /** Lưu cả aggregate. Ghi xuống DB ngay (flush) để cổng khác có FK tới đơn dùng được trong cùng giao dịch. */
    void save(Order order);
}
