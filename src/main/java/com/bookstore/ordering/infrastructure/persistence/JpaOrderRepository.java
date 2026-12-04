package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.order.Order;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
class JpaOrderRepository implements OrderRepository {
    private final OrderJpaRepository jpa;

    JpaOrderRepository(OrderJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return jpa.findById(id.value()).map(OrderMapper::toDomain);
    }

    @Override
    public void save(Order order) {
        // version null → persist, ngược lại → merge (+ kiểm tra version). Flush ngay để FK từ module khác thấy đơn.
        jpa.saveAndFlush(OrderMapper.toEntity(order));
    }
}
