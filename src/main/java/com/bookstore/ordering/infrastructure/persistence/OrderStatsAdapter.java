package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.BestSellingBook;
import com.bookstore.ordering.OrderRevenue;
import com.bookstore.ordering.OrderStatsPort;
import com.bookstore.ordering.domain.order.OrderStatus;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
class OrderStatsAdapter implements OrderStatsPort {
    private final EntityManager em;

    OrderStatsAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public Map<String, Long> countByStatus() {
        var result = new LinkedHashMap<String, Long>();
        Arrays.stream(OrderStatus.values()).forEach(s -> result.put(s.name(), 0L));
        em.createQuery("select o.status, count(o) from OrderJpaEntity o group by o.status", Object[].class)
                .getResultList()
                .forEach(row -> result.put(((OrderStatus) row[0]).name(), (Long) row[1]));
        return result;
    }

    @Override
    public OrderRevenue revenue(Instant from, Instant to) {
        var row = em.createQuery("""
                        select count(o), coalesce(sum(o.subtotal), 0L), coalesce(sum(o.total), 0L)
                        from OrderJpaEntity o
                        where o.status = :delivered and o.deliveredAt >= :from and o.deliveredAt < :to""", Object[].class)
                .setParameter("delivered", OrderStatus.DELIVERED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return new OrderRevenue(((Number) row[0]).longValue(), ((Number) row[1]).longValue(), ((Number) row[2]).longValue());
    }

    @Override
    public List<BestSellingBook> bestSellers(Instant from, Instant to, int limit) {
        return em.createQuery("""
                        select i.bookId, max(i.titleSnapshot), sum(i.quantity), sum(i.lineTotal)
                        from OrderItemJpaEntity i join i.order o
                        where o.status = :delivered and o.deliveredAt >= :from and o.deliveredAt < :to
                        group by i.bookId
                        order by sum(i.quantity) desc, i.bookId""", Object[].class)
                .setParameter("delivered", OrderStatus.DELIVERED)
                .setParameter("from", from)
                .setParameter("to", to)
                .setMaxResults(limit)
                .getResultList().stream()
                .map(r -> new BestSellingBook((UUID) r[0], (String) r[1], ((Number) r[2]).longValue(),
                        ((Number) r[3]).longValue()))
                .toList();
    }
}
