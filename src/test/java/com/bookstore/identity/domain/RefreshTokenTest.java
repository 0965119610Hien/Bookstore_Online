package com.bookstore.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static RefreshToken issue() {
        return RefreshToken.issue(UUID.randomUUID(), UUID.randomUUID(), "hash", "JUnit", T0, Duration.ofDays(7));
    }

    @Test
    void issuedTokenIsUsableUntilExpiry() {
        var token = issue();

        assertThat(token.isRevoked()).isFalse();
        assertThat(token.expiresAt()).isEqualTo(T0.plus(Duration.ofDays(7)));
        assertThat(token.isExpired(T0.plus(Duration.ofDays(7)).minusSeconds(1))).isFalse();
        assertThat(token.isExpired(T0.plus(Duration.ofDays(7)))).isTrue();
    }

    @Test
    void rotateRevokesAndLinksToReplacement() {
        var token = issue();
        var newId = UUID.randomUUID();

        token.rotate(newId, T0.plusSeconds(5));

        assertThat(token.isRevoked()).isTrue();
        assertThat(token.revokedAt()).isEqualTo(T0.plusSeconds(5));
        assertThat(token.replacedBy()).isEqualTo(newId);
        assertThatThrownBy(() -> token.rotate(UUID.randomUUID(), T0)).extracting("code").isEqualTo("TOKEN_ALREADY_REVOKED");
    }

    @Test
    void revokeIsIdempotentAndKeepsFirstTimestamp() {
        var token = issue();
        token.revoke(T0.plusSeconds(1));
        token.revoke(T0.plusSeconds(99));
        assertThat(token.revokedAt()).isEqualTo(T0.plusSeconds(1));
        assertThat(token.replacedBy()).isNull();
    }

    @Test
    void issueRejectsBadInputAndTruncatesUserAgent() {
        assertThatThrownBy(() -> RefreshToken.issue(UUID.randomUUID(), UUID.randomUUID(), " ", null, T0, Duration.ofDays(1)))
                .extracting("code").isEqualTo("TOKEN_HASH_REQUIRED");
        assertThatThrownBy(() -> RefreshToken.issue(UUID.randomUUID(), UUID.randomUUID(), "h", null, T0, Duration.ZERO))
                .extracting("code").isEqualTo("TOKEN_TTL_INVALID");
        var token = RefreshToken.issue(UUID.randomUUID(), UUID.randomUUID(), "h", "x".repeat(400), T0, Duration.ofDays(1));
        assertThat(token.userAgent()).hasSize(255);
    }
}
