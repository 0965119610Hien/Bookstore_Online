package com.bookstore.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.application.IdentityFakes.FakeHasher;
import com.bookstore.identity.application.IdentityFakes.FakeIssuer;
import com.bookstore.identity.application.IdentityFakes.InMemoryAccounts;
import com.bookstore.identity.application.IdentityFakes.InMemoryTokens;
import com.bookstore.testsupport.MutableClock;
import com.bookstore.testsupport.RecordingAuditLogger;
import com.bookstore.testsupport.RecordingEventPublisher;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthFacadeTest {
    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final InMemoryTokens tokens = new InMemoryTokens();
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private final AuthProperties props = new AuthProperties("s".repeat(40), Duration.ofMinutes(15), Duration.ofDays(7));
    private AuthFacade auth;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        var register = new RegisterAccountUseCase(accounts, new FakeHasher(), new RecordingEventPublisher(),
                new RecordingAuditLogger(), clock);
        auth = new AuthFacade(accounts, tokens, new FakeHasher(), new FakeIssuer(), props, clock);
        accountId = register.handle(new RegisterAccountCommand("an@example.com", "matkhau123", "An", "CUSTOMER", null)).id();
    }

    @Test
    void loginReturnsTokensAndStoresOnlyTheRefreshTokenHash() {
        var session = auth.login("AN@example.com", "matkhau123", "JUnit");

        assertThat(session.accessToken()).isEqualTo("jwt:" + accountId + ":CUSTOMER");
        assertThat(session.tokenType()).isEqualTo("Bearer");
        assertThat(session.expiresInSeconds()).isEqualTo(900);
        assertThat(session.account().email()).isEqualTo("an@example.com");
        assertThat(tokens.byId).hasSize(1);
        var stored = tokens.byId.values().iterator().next();
        assertThat(stored.tokenHash()).isEqualTo(TokenCodec.hash(session.refreshToken())).isNotEqualTo(session.refreshToken());
        assertThat(stored.expiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(7)));
        assertThat(stored.userAgent()).isEqualTo("JUnit");
    }

    @Test
    void wrongPasswordUnknownEmailAndMalformedEmailGiveTheSameError() {
        for (var attempt : new String[][]{{"an@example.com", "sai-mat-khau1"}, {"nobody@example.com", "matkhau123"}, {"khong-hop-le", "matkhau123"}}) {
            assertThatThrownBy(() -> auth.login(attempt[0], attempt[1], null))
                    .extracting("code", "message")
                    .containsExactly("AUTH_INVALID_CREDENTIALS", "Sai email hoặc mật khẩu");
        }
        assertThat(tokens.byId).isEmpty();
    }

    @Test
    void lockedAccountCannotLoginEvenWithCorrectPassword() {
        accounts.byId.get(accountId).lock(clock.instant());

        assertThatThrownBy(() -> auth.login("an@example.com", "matkhau123", null))
                .extracting("code").isEqualTo("AUTH_ACCOUNT_LOCKED");
    }

    @Test
    void lockedAccountWithWrongPasswordStillLooksLikeBadCredentials() {
        accounts.byId.get(accountId).lock(clock.instant());

        assertThatThrownBy(() -> auth.login("an@example.com", "sai-mat-khau1", null))
                .extracting("code").isEqualTo("AUTH_INVALID_CREDENTIALS");
    }

    @Test
    void refreshRotatesTheTokenAndRevokesTheOldOne() {
        var first = auth.login("an@example.com", "matkhau123", null);
        clock.advance(Duration.ofMinutes(10));

        var second = auth.refresh(first.refreshToken(), "JUnit");

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(second.accessToken()).startsWith("jwt:");
        var old = tokens.findByTokenHash(TokenCodec.hash(first.refreshToken())).orElseThrow();
        var current = tokens.findByTokenHash(TokenCodec.hash(second.refreshToken())).orElseThrow();
        assertThat(old.isRevoked()).isTrue();
        assertThat(old.replacedBy()).isEqualTo(current.id());
        assertThat(current.isRevoked()).isFalse();
        assertThat(current.expiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(7)));
        assertThat(tokens.activeCount(accountId)).isEqualTo(1);
    }

    @Test
    void reusingAnOldRefreshTokenIsRejectedAndRevokesEveryTokenOfTheAccount() {
        var first = auth.login("an@example.com", "matkhau123", null);
        var second = auth.refresh(first.refreshToken(), null);

        assertThatThrownBy(() -> auth.refresh(first.refreshToken(), null))
                .extracting("code").isEqualTo("AUTH_TOKEN_INVALID");

        assertThat(tokens.activeCount(accountId)).isZero();
        assertThatThrownBy(() -> auth.refresh(second.refreshToken(), null))
                .extracting("code").isEqualTo("AUTH_TOKEN_INVALID");
    }

    @Test
    void expiredUnknownAndBlankRefreshTokensAreRejected() {
        var session = auth.login("an@example.com", "matkhau123", null);
        clock.advance(Duration.ofDays(7));

        assertThatThrownBy(() -> auth.refresh(session.refreshToken(), null)).extracting("code").isEqualTo("AUTH_TOKEN_INVALID");
        assertThatThrownBy(() -> auth.refresh("khong-ton-tai", null)).extracting("code").isEqualTo("AUTH_TOKEN_INVALID");
        assertThatThrownBy(() -> auth.refresh(null, null)).extracting("code").isEqualTo("AUTH_TOKEN_INVALID");
    }

    @Test
    void refreshFailsOnceTheAccountIsLocked() {
        var session = auth.login("an@example.com", "matkhau123", null);
        accounts.byId.get(accountId).lock(clock.instant());

        assertThatThrownBy(() -> auth.refresh(session.refreshToken(), null))
                .extracting("code").isEqualTo("AUTH_ACCOUNT_LOCKED");
    }

    @Test
    void refreshUsesTheCurrentRoleOfTheAccount() {
        var session = auth.login("an@example.com", "matkhau123", null);
        accounts.byId.get(accountId).changeRole(com.bookstore.identity.domain.Role.SHIPPER, clock.instant());

        var refreshed = auth.refresh(session.refreshToken(), null);

        assertThat(refreshed.accessToken()).endsWith(":SHIPPER");
        assertThat(refreshed.account().role()).isEqualTo("SHIPPER");
    }

    @Test
    void logoutRevokesTheTokenAndIsIdempotent() {
        var session = auth.login("an@example.com", "matkhau123", null);

        auth.logout(session.refreshToken());
        auth.logout(session.refreshToken());

        assertThat(tokens.activeCount(accountId)).isZero();
        assertThatThrownBy(() -> auth.refresh(session.refreshToken(), null)).extracting("code").isEqualTo("AUTH_TOKEN_INVALID");
        assertThatCode(() -> auth.logout("khong-ton-tai")).doesNotThrowAnyException();
        assertThatCode(() -> auth.logout(null)).doesNotThrowAnyException();
        assertThatCode(() -> auth.logout("  ")).doesNotThrowAnyException();
    }

    @Test
    void meReturnsTheAccountOrNotFound() {
        assertThat(auth.me(accountId).email()).isEqualTo("an@example.com");
        assertThatThrownBy(() -> auth.me(UUID.randomUUID())).extracting("code").isEqualTo("ACCOUNT_NOT_FOUND");
    }
}
