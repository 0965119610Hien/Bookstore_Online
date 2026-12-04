package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.CashStatsPort;
import com.bookstore.payment.CashTotal;
import com.bookstore.payment.ShipperCash;
import com.bookstore.payment.domain.CashStatus;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
class CashStatsAdapter implements CashStatsPort {
    private final EntityManager em;

    CashStatsAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public CashTotal outstanding() {
        var row = em.createQuery("""
                        select count(p), coalesce(sum(p.amount), 0L)
                        from CashPaymentJpaEntity p where p.status = :collected""", Object[].class)
                .setParameter("collected", CashStatus.COLLECTED)
                .getSingleResult();
        return total(row);
    }

    @Override
    public List<ShipperCash> outstandingByShipper(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return em.createQuery("""
                        select p.collectedBy, count(p), coalesce(sum(p.amount), 0L)
                        from CashPaymentJpaEntity p
                        where p.status = :collected
                        group by p.collectedBy
                        order by sum(p.amount) desc, p.collectedBy""", Object[].class)
                .setParameter("collected", CashStatus.COLLECTED)
                .setMaxResults(limit)
                .getResultList().stream()
                .map(r -> new ShipperCash((UUID) r[0], ((Number) r[1]).longValue(), ((Number) r[2]).longValue()))
                .toList();
    }

    @Override
    public CashTotal remitted(Instant from, Instant to) {
        var row = em.createQuery("""
                        select count(p), coalesce(sum(p.amount), 0L)
                        from CashPaymentJpaEntity p
                        where p.status = :remitted and p.remittedAt >= :from and p.remittedAt < :to""", Object[].class)
                .setParameter("remitted", CashStatus.REMITTED)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        return total(row);
    }

    private static CashTotal total(Object[] row) {
        return new CashTotal(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
    }
}
