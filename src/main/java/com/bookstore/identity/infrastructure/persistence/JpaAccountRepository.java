package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaAccountRepository implements AccountRepository {
    private final AccountJpaRepository jpa;

    JpaAccountRepository(AccountJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return jpa.findById(id).map(IdentityMapper::toDomain);
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return jpa.findByEmail(email).map(IdentityMapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpa.existsByEmail(email);
    }

    @Override
    public List<Account> findByRoleAndStatus(Role role, AccountStatus status) {
        return jpa.findByRoleAndStatusOrderByEmailAsc(role, status).stream().map(IdentityMapper::toDomain).toList();
    }

    @Override
    public void save(Account account) {
        jpa.save(IdentityMapper.toEntity(account));
    }
}
