package com.bookstore.identity.domain;

import com.bookstore.shared.domain.DomainException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Refresh token: chỉ lưu băm SHA-256. Mỗi lần refresh thì token cũ bị thu hồi và trỏ tới token mới. */
public class RefreshToken {
    private static final int USER_AGENT_MAX = 255;

    private final UUID id;
    private final UUID accountId;
    private final String tokenHash;
    private final Instant expiresAt;
    private Instant revokedAt;
    private UUID replacedBy;
    private final String userAgent;
    private final Instant createdAt;
    private final Integer version;

    private RefreshToken(UUID id, UUID accountId, String tokenHash, Instant expiresAt, Instant revokedAt,
                         UUID replacedBy, String userAgent, Instant createdAt, Integer version) {
        this.id = id;
        this.accountId = accountId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.revokedAt = revokedAt;
        this.replacedBy = replacedBy;
        this.userAgent = userAgent;
        this.createdAt = createdAt;
        this.version = version;
    }

    public static RefreshToken issue(UUID id, UUID accountId, String tokenHash, String userAgent,
                                     Instant now, Duration ttl) {
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new DomainException("TOKEN_HASH_REQUIRED", "Thiếu băm token");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new DomainException("TOKEN_TTL_INVALID", "Thời hạn token phải dương");
        }
        var ua = userAgent == null ? null
                : userAgent.length() > USER_AGENT_MAX ? userAgent.substring(0, USER_AGENT_MAX) : userAgent;
        return new RefreshToken(id, accountId, tokenHash, now.plus(ttl), null, null, ua, now, null);
    }

    public static RefreshToken restore(UUID id, UUID accountId, String tokenHash, Instant expiresAt, Instant revokedAt,
                                       UUID replacedBy, String userAgent, Instant createdAt, Integer version) {
        return new RefreshToken(id, accountId, tokenHash, expiresAt, revokedAt, replacedBy, userAgent, createdAt, version);
    }

    /** Xoay vòng: thu hồi token này và ghi lại token thay thế. */
    public void rotate(UUID newTokenId, Instant now) {
        if (isRevoked()) {
            throw new DomainException("TOKEN_ALREADY_REVOKED", "Token đã bị thu hồi");
        }
        revokedAt = now;
        replacedBy = newTokenId;
    }

    /** Thu hồi (đăng xuất, khóa tài khoản). Gọi lại không có tác dụng. */
    public void revoke(Instant now) {
        if (!isRevoked()) {
            revokedAt = now;
        }
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public UUID id() { return id; }
    public UUID accountId() { return accountId; }
    public String tokenHash() { return tokenHash; }
    public Instant expiresAt() { return expiresAt; }
    public Instant revokedAt() { return revokedAt; }
    public UUID replacedBy() { return replacedBy; }
    public String userAgent() { return userAgent; }
    public Instant createdAt() { return createdAt; }
    public Integer version() { return version; }
}
