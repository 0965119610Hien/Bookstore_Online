package com.bookstore.delivery.infrastructure.persistence;

import com.bookstore.delivery.application.query.DeliveryDetailView;
import com.bookstore.delivery.application.query.DeliveryQueries;
import com.bookstore.delivery.application.query.DeliverySummaryView;
import com.bookstore.delivery.domain.DeliveryStatus;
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
class JpaDeliveryQueries implements DeliveryQueries {
    private static final String SUMMARY_SELECT = """
            select new com.bookstore.delivery.application.query.DeliverySummaryView(
                d.id, d.orderId, d.orderNo, cast(d.status as String), d.receiverName, d.receiverPhone, d.address,
                d.codAmount, d.assignedAt, d.pickedUpAt, d.deliveredAt)
            from DeliveryJpaEntity d""";

    /** Cột được phép sắp xếp (tránh đưa chuỗi từ client vào JPQL). */
    private static final Map<String, String> SORTABLE = Map.of(
            "assignedAt", "d.assignedAt", "codAmount", "d.codAmount", "orderNo", "d.orderNo");

    private final EntityManager em;

    JpaDeliveryQueries(EntityManager em) {
        this.em = em;
    }

    @Override
    public Page<DeliverySummaryView> findForShipper(UUID shipperId, String status, Pageable pageable) {
        var where = new StringBuilder(" where d.shipperId = :shipperId");
        var params = new HashMap<String, Object>();
        params.put("shipperId", shipperId);
        if (status != null) {
            where.append(" and d.status = :status");
            params.put("status", DeliveryStatus.valueOf(status));
        }
        var query = em.createQuery(SUMMARY_SELECT + where + orderBy(pageable.getSort()), DeliverySummaryView.class);
        var count = em.createQuery("select count(d) from DeliveryJpaEntity d" + where, Long.class);
        params.forEach((k, v) -> {
            query.setParameter(k, v);
            count.setParameter(k, v);
        });
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());
        return new PageImpl<>(query.getResultList(), pageable, count.getSingleResult());
    }

    @Override
    public Optional<DeliveryDetailView> findDetailForShipper(UUID deliveryId, UUID shipperId) {
        return em.createQuery("select d from DeliveryJpaEntity d where d.id = :id and d.shipperId = :shipperId",
                        DeliveryJpaEntity.class)
                .setParameter("id", deliveryId)
                .setParameter("shipperId", shipperId)
                .getResultStream()
                .findFirst()
                .map(d -> new DeliveryDetailView(d.id, d.orderId, d.orderNo, d.status.name(), d.receiverName,
                        d.receiverPhone, d.address, d.codAmount, d.reason, d.assignedAt, d.pickedUpAt, d.deliveredAt,
                        d.closedAt, List.of()));
    }

    /** Mặc định mới giao trước; id để thứ tự ổn định khi trùng thời điểm. */
    private static String orderBy(Sort sort) {
        var parts = sort.stream()
                .filter(o -> SORTABLE.containsKey(o.getProperty()))
                .map(o -> SORTABLE.get(o.getProperty()) + (o.isAscending() ? " asc" : " desc"))
                .toList();
        return " order by " + (parts.isEmpty() ? "d.assignedAt desc" : String.join(", ", parts)) + ", d.id";
    }
}
