package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.application.query.AccountQueries;
import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JpaAccountQueries implements AccountQueries {
    private final AccountJpaRepository jpa;

    JpaAccountQueries(AccountJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AccountView> search(String role, String status, String keyword, Pageable pageable) {
        Specification<AccountJpaEntity> spec = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (role != null && !role.isBlank()) {
                predicates.add(cb.equal(root.get("role"), Role.parse(role)));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), AccountStatus.parse(status)));
            }
            if (keyword != null && !keyword.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("email")), "%" + keyword.strip().toLowerCase(Locale.ROOT) + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return jpa.findAll(spec, pageable)
                .map(e -> new AccountView(e.id, e.email, e.role.name(), e.status.name(), e.createdAt, e.updatedAt));
    }
}
