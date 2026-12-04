package com.bookstore.identity.infrastructure.persistence;

import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.RefreshToken;

/** Domain ⇄ entity JPA cho identity. */
final class IdentityMapper {
    private IdentityMapper() {}

    static Account toDomain(AccountJpaEntity e) {
        return Account.restore(e.id, e.email, e.passwordHash, e.role, e.status, e.createdAt, e.updatedAt, e.version);
    }

    static AccountJpaEntity toEntity(Account a) {
        var e = new AccountJpaEntity();
        e.id = a.id();
        e.email = a.email();
        e.passwordHash = a.passwordHash();
        e.role = a.role();
        e.status = a.status();
        e.createdAt = a.createdAt();
        e.updatedAt = a.updatedAt();
        e.version = a.version();
        return e;
    }

    static RefreshToken toDomain(RefreshTokenJpaEntity e) {
        return RefreshToken.restore(e.id, e.accountId, e.tokenHash, e.expiresAt, e.revokedAt, e.replacedBy,
                e.userAgent, e.createdAt, e.version);
    }

    static RefreshTokenJpaEntity toEntity(RefreshToken t) {
        var e = new RefreshTokenJpaEntity();
        e.id = t.id();
        e.accountId = t.accountId();
        e.tokenHash = t.tokenHash();
        e.expiresAt = t.expiresAt();
        e.revokedAt = t.revokedAt();
        e.replacedBy = t.replacedBy();
        e.userAgent = t.userAgent();
        e.createdAt = t.createdAt();
        e.version = t.version();
        return e;
    }
}
