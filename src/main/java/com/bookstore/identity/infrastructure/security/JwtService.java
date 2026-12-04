package com.bookstore.identity.infrastructure.security;

import com.bookstore.identity.application.AccessTokenIssuer;
import com.bookstore.identity.application.AuthProperties;
import com.bookstore.shared.application.CurrentUser;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

/** Cấp và kiểm tra access token JWT (HS256). Token mang id tài khoản (subject) và role. */
@Component
class JwtService implements AccessTokenIssuer {
    private final SecretKey key;
    private final AuthProperties props;
    private final Clock clock;

    JwtService(AuthProperties props, Clock clock) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.props = props;
        this.clock = clock;
    }

    @Override
    public String issue(UUID accountId, String role, Instant now) {
        return Jwts.builder()
                .subject(accountId.toString())
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(props.accessTtl())))
                .signWith(key)
                .compact();
    }

    /** Rỗng nếu token sai chữ ký, hết hạn hoặc thiếu thông tin. */
    Optional<CurrentUser> parse(String token) {
        try {
            var claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            var role = claims.get("role", String.class);
            if (claims.getSubject() == null || role == null) {
                return Optional.empty();
            }
            return Optional.of(new CurrentUser(UUID.fromString(claims.getSubject()), role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
