package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.application.query.CashPaymentView;
import com.bookstore.payment.application.query.PaymentQueries;
import com.bookstore.payment.application.query.ShipperCashView;
import com.bookstore.payment.domain.CashStatus;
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
class JpaPaymentQueries implements PaymentQueries {
    private static final String VIEW_SELECT = """
            select new com.bookstore.payment.application.query.CashPaymentView(
                p.id, p.orderId, p.orderNo, p.amount, cast(p.method as String), cast(p.status as String),
                p.collectedBy, p.collectedAt, p.remittedTo, p.remittedAt, p.voidedAt, p.createdAt)
            from CashPaymentJpaEntity p""";

    /** Cột được phép sắp xếp (tránh đưa chuỗi từ client vào JPQL). */
    private static final Map<String, String> SORTABLE = Map.of(
            "createdAt", "p.createdAt", "collectedAt", "p.collectedAt", "remittedAt", "p.remittedAt",
            "amount", "p.amount", "orderNo", "p.orderNo");

    private final EntityManager em;

    JpaPaymentQueries(EntityManager em) {
        this.em = em;
    }

    @Override
    public Page<CashPaymentView> findForStaff(String status, UUID shipperId, String orderNo, Pageable pageable) {
        var where = new StringBuilder(" where 1 = 1");
        var params = new HashMap<String, Object>();
        if (status != null) {
            where.append(" and p.status = :status");
            params.put("status", CashStatus.valueOf(status));
        }
        if (shipperId != null) {
            where.append(" and p.collectedBy = :shipperId");
            params.put("shipperId", shipperId);
        }
        if (orderNo != null) {
            where.append(" and upper(p.orderNo) like :orderNo escape '\\'");
            params.put("orderNo", "%" + escapeLike(orderNo.toUpperCase()) + "%");
        }
        var query = em.createQuery(VIEW_SELECT + where + orderBy(pageable.getSort()), CashPaymentView.class);
        var count = em.createQuery("select count(p) from CashPaymentJpaEntity p" + where, Long.class);
        params.forEach((k, v) -> {
            query.setParameter(k, v);
            count.setParameter(k, v);
        });
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());
        return new PageImpl<>(query.getResultList(), pageable, count.getSingleResult());
    }

    @Override
    public Optional<CashPaymentView> findById(UUID paymentId) {
        return em.createQuery(VIEW_SELECT + " where p.id = :id", CashPaymentView.class)
                .setParameter("id", paymentId)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<ShipperCashView> outstandingByShipper() {
        return em.createQuery("""
                        select new com.bookstore.payment.application.query.ShipperCashView(
                            p.collectedBy, count(p), coalesce(sum(p.amount), 0L))
                        from CashPaymentJpaEntity p
                        where p.status = :collected
                        group by p.collectedBy
                        order by sum(p.amount) desc, p.collectedBy""", ShipperCashView.class)
                .setParameter("collected", CashStatus.COLLECTED)
                .getResultList();
    }

    /** Ký tự đại diện của LIKE trong chuỗi người dùng nhập được hiểu theo nghĩa đen. */
    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** Mặc định mới tạo trước; id để thứ tự ổn định khi trùng thời điểm. */
    private static String orderBy(Sort sort) {
        var parts = sort.stream()
                .filter(o -> SORTABLE.containsKey(o.getProperty()))
                .map(o -> SORTABLE.get(o.getProperty()) + (o.isAscending() ? " asc" : " desc"))
                .toList();
        return " order by " + (parts.isEmpty() ? "p.createdAt desc" : String.join(", ", parts)) + ", p.id";
    }
}
