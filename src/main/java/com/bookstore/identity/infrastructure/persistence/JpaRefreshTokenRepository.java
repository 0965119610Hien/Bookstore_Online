package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.domain.RefreshToken;
import com.bookstore.identity.domain.RefreshTokenRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaRefreshTokenRepository implements RefreshTokenRepository {
    private final RefreshTokenJpaRepository jpa;

    JpaRefreshTokenRepository(RefreshTokenJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        return jpa.findByTokenHash(tokenHash).map(IdentityMapper::toDomain);
    }

    @Override
    public void save(RefreshToken token) {
        jpa.save(IdentityMapper.toEntity(token));
    }

    @Override
    public void revokeAllByAccountId(UUID accountId, Instant now) {
        jpa.revokeAllActive(accountId, now);
    }
}
