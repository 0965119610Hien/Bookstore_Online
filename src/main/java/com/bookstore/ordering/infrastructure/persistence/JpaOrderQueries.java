package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.application.query.OrderDetailView;
import com.bookstore.ordering.application.query.OrderQueries;
import com.bookstore.ordering.application.query.OrderSummaryView;
import com.bookstore.ordering.domain.order.OrderStatus;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Truy vấn đọc: chiếu thẳng ra view bằng JPQL, không dựng aggregate.
 * JPQL dựng động theo điều kiện có mặt (tránh tham số null mà PostgreSQL không đoán được kiểu).
 */
@Component
class JpaOrderQueries implements OrderQueries {
    private static final String SUMMARY_SELECT = """
            select new com.bookstore.ordering.application.query.OrderSummaryView(
                o.id, o.orderNo, cast(o.status as String), o.total,
                (select coalesce(sum(i.quantity), 0L) from OrderItemJpaEntity i where i.order = o),
                o.receiverName, o.receiverPhone, o.placedAt)
            from OrderJpaEntity o""";

    /** Cột được phép sắp xếp (tránh đưa chuỗi từ client vào JPQL). */
    private static final Map<String, String> SORTABLE = Map.of("placedAt", "o.placedAt", "total", "o.total");

    private final EntityManager em;
    private final OrderJpaRepository orders;

    JpaOrderQueries(EntityManager em, OrderJpaRepository orders) {
        this.em = em;
        this.orders = orders;
    }

    @Override
    public Page<OrderSummaryView> findByCustomer(UUID customerId, Pageable pageable) {
        return page(" where o.customerId = :customerId", Map.of("customerId", customerId), pageable);
    }

    @Override
    public Page<OrderSummaryView> search(String status, String keyword, Pageable pageable) {
        var where = new StringBuilder(" where 1 = 1");
        var params = new HashMap<String, Object>();
        if (status != null) {
            where.append(" and o.status = :status");
            params.put("status", OrderStatus.valueOf(status));
        }
        if (keyword != null) {
            where.append(" and (lower(o.orderNo) like :kw or o.receiverPhone like :kw)");
            params.put("kw", "%" + keyword.toLowerCase() + "%");
        }
        return page(where.toString(), params, pageable);
    }

    private Page<OrderSummaryView> page(String where, Map<String, ?> params, Pageable pageable) {
        var query = em.createQuery(SUMMARY_SELECT + where + orderBy(pageable.getSort()), OrderSummaryView.class);
        var count = em.createQuery("select count(o) from OrderJpaEntity o" + where, Long.class);
        params.forEach((k, v) -> {
            query.setParameter(k, v);
            count.setParameter(k, v);
        });
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());
        return new PageImpl<>(query.getResultList(), pageable, count.getSingleResult());
    }

    private static String orderBy(Sort sort) {
        var parts = sort.stream()
                .filter(o -> SORTABLE.containsKey(o.getProperty()))
                .map(o -> SORTABLE.get(o.getProperty()) + (o.isAscending() ? " asc" : " desc"))
                .toList();
        return parts.isEmpty() ? " order by o.placedAt desc" : " order by " + String.join(", ", parts);
    }

    @Override
    public Optional<OrderDetailView> findDetail(UUID orderId) {
        return orders.findById(orderId).map(JpaOrderQueries::toDetail);
    }

    private static OrderDetailView toDetail(OrderJpaEntity o) {
        var lines = o.items.stream()
                .map(i -> new OrderDetailView.Line(i.id, i.bookId, i.titleSnapshot, i.unitPrice, i.quantity, i.lineTotal))
                .toList();
        var history = o.history.stream()
                .map(h -> new OrderDetailView.StatusChangeView(
                        h.fromStatus != null ? h.fromStatus.name() : null, h.toStatus.name(),
                        h.actorRole != null ? h.actorRole.name() : null, h.reason, h.createdAt))
                .toList();
        return new OrderDetailView(o.id, o.orderNo, o.customerId, o.status.name(), o.paymentMethod.name(),
                o.receiverName, o.receiverPhone, o.shippingAddress, o.subtotal, o.shippingFee, o.total, o.note,
                o.reason, o.handledBy, o.shipperId, o.placedAt, o.confirmedAt, o.deliveredAt, lines, history,
                List.of());
    }
}
