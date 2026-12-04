package com.bookstore.identity.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.application.AuthProperties;
import com.bookstore.shared.application.CurrentUser;
import com.bookstore.testsupport.MutableClock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {
    private static final String SECRET = "unit-test-secret-unit-test-secret-32b!";
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private final JwtService jwt = new JwtService(new AuthProperties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)), clock);

    @Test
    void issuedTokenRoundTripsIdAndRole() {
        var id = UUID.randomUUID();

        var token = jwt.issue(id, "SALES_STAFF", clock.instant());

        assertThat(jwt.parse(token)).contains(new CurrentUser(id, "SALES_STAFF"));
    }

    @Test
    void tokenExpiresAfterTheAccessTtl() {
        var token = jwt.issue(UUID.randomUUID(), "CUSTOMER", clock.instant());

        clock.advance(Duration.ofMinutes(15).minusSeconds(1));
        assertThat(jwt.parse(token)).isPresent();
        clock.advance(Duration.ofSeconds(2));
        assertThat(jwt.parse(token)).isEmpty();
    }

    @Test
    void tamperedAndForeignTokensAreRejected() {
        var token = jwt.issue(UUID.randomUUID(), "ADMIN", clock.instant());
        var tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        var foreign = Jwts.builder().subject(UUID.randomUUID().toString()).claim("role", "ADMIN")
                .expiration(Date.from(clock.instant().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor("another-secret-another-secret-32bytes!".getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwt.parse(tampered)).isEmpty();
        assertThat(jwt.parse(foreign)).isEmpty();
        assertThat(jwt.parse("khong.phai.jwt")).isEmpty();
        assertThat(jwt.parse("")).isEmpty();
    }

    @Test
    void unsignedTokenAndTokenWithoutRoleAreRejected() {
        var unsigned = Jwts.builder().subject(UUID.randomUUID().toString()).claim("role", "ADMIN").compact();
        var noRole = Jwts.builder().subject(UUID.randomUUID().toString())
                .expiration(Date.from(clock.instant().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        var badSubject = Jwts.builder().subject("khong-phai-uuid").claim("role", "ADMIN")
                .expiration(Date.from(clock.instant().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();

        assertThat(jwt.parse(unsigned)).isEmpty();
        assertThat(jwt.parse(noRole)).isEmpty();
        assertThat(jwt.parse(badSubject)).isEmpty();
    }

    @Test
    void secretShorterThan32BytesIsRefused() {
        assertThatThrownBy(() -> new JwtService(new AuthProperties("short", Duration.ofMinutes(15), Duration.ofDays(7)), clock))
                .isInstanceOf(RuntimeException.class);
    }
}
