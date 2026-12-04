package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface AccountJpaRepository extends JpaRepository<AccountJpaEntity, UUID>, JpaSpecificationExecutor<AccountJpaEntity> {
    Optional<AccountJpaEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    List<AccountJpaEntity> findByRoleAndStatusOrderByEmailAsc(Role role, AccountStatus status);
}
