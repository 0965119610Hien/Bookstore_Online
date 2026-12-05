package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.BookStatsPort;
import com.bookstore.catalog.domain.BookStatus;
import jakarta.persistence.EntityManager;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Adapter PostgreSQL của {@link BookStatsPort}. */
@Repository
@Transactional(readOnly = true)
class JpaBookStatsPort implements BookStatsPort {
    private final EntityManager em;

    JpaBookStatsPort(EntityManager em) {
        this.em = em;
    }

    @Override
    public Map<String, Long> countByStatus() {
        var counts = new LinkedHashMap<String, Long>();
        for (var status : BookStatus.values()) {
            counts.put(status.name(), 0L);
        }
        em.createQuery("select b.status, count(b) from BookJpaEntity b group by b.status", Object[].class)
                .getResultList()
                .forEach(row -> counts.put(((BookStatus) row[0]).name(), (Long) row[1]));
        return counts;
    }

    @Override
    public Set<UUID> activeBookIds() {
        return Set.copyOf(em.createQuery("select b.id from BookJpaEntity b where b.status = :status", UUID.class)
                .setParameter("status", BookStatus.ACTIVE)
                .getResultList());
    }
}
