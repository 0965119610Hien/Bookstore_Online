package com.bookstore.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "identity", name = "refresh_tokens")
class RefreshTokenJpaEntity {
    @Id UUID id;
    @Column(name = "account_id", nullable = false) UUID accountId;
    @Column(name = "token_hash", nullable = false) String tokenHash;
    @Column(name = "expires_at", nullable = false) Instant expiresAt;
    @Column(name = "revoked_at") Instant revokedAt;
    @Column(name = "replaced_by") UUID replacedBy;
    @Column(name = "user_agent") String userAgent;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Version Integer version;

    protected RefreshTokenJpaEntity() {}
}
