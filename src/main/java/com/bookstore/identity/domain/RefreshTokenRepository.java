package com.bookstore.identity.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {
    UUID nextId();

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    void save(RefreshToken token);

    /** Thu hồi mọi token còn hiệu lực của tài khoản (khóa tài khoản, đổi role, phát hiện dùng lại token cũ). */
    void revokeAllByAccountId(UUID accountId, Instant now);
}
