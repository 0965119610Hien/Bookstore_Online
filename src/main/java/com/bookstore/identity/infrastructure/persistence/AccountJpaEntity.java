package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "identity", name = "accounts")
class AccountJpaEntity {
    @Id UUID id;
    @Column(nullable = false) String email;
    @Column(name = "password_hash", nullable = false) String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false) Role role;
    @Enumerated(EnumType.STRING) @Column(nullable = false) AccountStatus status;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(name = "updated_at", nullable = false) Instant updatedAt;
    @Version Integer version;

    protected AccountJpaEntity() {}
}
