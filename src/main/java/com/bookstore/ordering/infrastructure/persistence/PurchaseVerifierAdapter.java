package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.PurchaseVerifierPort;
import com.bookstore.ordering.PurchasedLine;
import com.bookstore.ordering.domain.order.OrderStatus;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
class PurchaseVerifierAdapter implements PurchaseVerifierPort {
    private final EntityManager em;

    PurchaseVerifierAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public boolean hasDelivered(UUID accountId, UUID orderLineId) {
        return findDeliveredLine(accountId, orderLineId).isPresent();
    }

    @Override
    public Optional<PurchasedLine> findDeliveredLine(UUID accountId, UUID orderLineId) {
        return em.createQuery("""
                        select new com.bookstore.ordering.PurchasedLine(i.id, o.id, i.bookId)
                        from OrderItemJpaEntity i join i.order o
                        where i.id = :lineId and o.customerId = :accountId and o.status = :delivered""",
                        PurchasedLine.class)
                .setParameter("lineId", orderLineId)
                .setParameter("accountId", accountId)
                .setParameter("delivered", OrderStatus.DELIVERED)
                .getResultStream().findFirst();
    }
}
