package com.bookstore.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.application.IdentityFakes.FakeHasher;
import com.bookstore.identity.application.IdentityFakes.FakeIssuer;
import com.bookstore.identity.application.IdentityFakes.InMemoryAccounts;
import com.bookstore.identity.application.IdentityFakes.InMemoryTokens;
import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.Role;
import com.bookstore.testsupport.MutableClock;
import com.bookstore.testsupport.RecordingAuditLogger;
import com.bookstore.testsupport.RecordingEventPublisher;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountAdminServiceTest {
    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final InMemoryTokens tokens = new InMemoryTokens();
    private final RecordingAuditLogger audit = new RecordingAuditLogger();
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private AccountAdminService admin;
    private AuthFacade auth;
    private UUID adminId;
    private UUID customerId;

    @BeforeEach
    void setUp() {
        var register = new RegisterAccountUseCase(accounts, new FakeHasher(), new RecordingEventPublisher(), audit, clock);
        admin = new AccountAdminService(accounts, tokens, audit, clock);
        auth = new AuthFacade(accounts, tokens, new FakeHasher(), new FakeIssuer(),
                new AuthProperties("s".repeat(40), Duration.ofMinutes(15), Duration.ofDays(7)), clock);
        adminId = register.handle(new RegisterAccountCommand("admin@example.com", "matkhau123", "Admin", "ADMIN", null)).id();
        customerId = register.handle(new RegisterAccountCommand("an@example.com", "matkhau123", "An", "CUSTOMER", null)).id();
        audit.entries.clear();
    }

    @Test
    void lockMarksAccountLockedRevokesAllRefreshTokensAndAudits() {
        auth.login("an@example.com", "matkhau123", null);
        auth.login("an@example.com", "matkhau123", null);
        assertThat(tokens.activeCount(customerId)).isEqualTo(2);

        var view = admin.lock(adminId, customerId);

        assertThat(view.status()).isEqualTo("LOCKED");
        assertThat(accounts.byId.get(customerId).status()).isEqualTo(AccountStatus.LOCKED);
        assertThat(tokens.activeCount(customerId)).isZero();
        assertThat(audit.entries).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("ACCOUNT_LOCKED");
            assertThat(e.actorId()).isEqualTo(adminId);
            assertThat(e.entityId()).isEqualTo(customerId.toString());
        });
    }

    @Test
    void lockRecordsTheTrimmedReasonInTheAuditPayload() {
        admin.lock(adminId, customerId, "  Vi phạm điều khoản  ");

        assertThat(audit.entries).singleElement().satisfies(e ->
                assertThat(e.payload()).containsEntry("reason", "Vi phạm điều khoản").containsEntry("email", "an@example.com"));
    }

    @Test
    void lockWithBlankReasonOmitsItAndTooLongReasonIsRejected() {
        admin.lock(adminId, customerId, "   ");
        assertThat(audit.entries).singleElement().satisfies(e -> assertThat(e.payload()).doesNotContainKey("reason"));

        admin.unlock(adminId, customerId);
        audit.entries.clear();
        assertThatThrownBy(() -> admin.lock(adminId, customerId, "x".repeat(501)))
                .extracting("code").isEqualTo("ACCOUNT_LOCK_REASON_INVALID");
        assertThat(accounts.byId.get(customerId).isActive()).isTrue();
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void unlockRestoresAccess() {
        admin.lock(adminId, customerId);

        var view = admin.unlock(adminId, customerId);

        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(auth.login("an@example.com", "matkhau123", null).accessToken()).isNotBlank();
        assertThat(audit.actions()).containsExactly("ACCOUNT_LOCKED", "ACCOUNT_UNLOCKED");
    }

    @Test
    void adminCannotLockUnlockOrChangeRoleOfThemselves() {
        assertThatThrownBy(() -> admin.lock(adminId, adminId)).extracting("code").isEqualTo("ACCOUNT_SELF_MODIFY");
        assertThatThrownBy(() -> admin.unlock(adminId, adminId)).extracting("code").isEqualTo("ACCOUNT_SELF_MODIFY");
        assertThatThrownBy(() -> admin.changeRole(adminId, adminId, "CUSTOMER")).extracting("code").isEqualTo("ACCOUNT_SELF_MODIFY");
        assertThat(accounts.byId.get(adminId).isActive()).isTrue();
        assertThat(accounts.byId.get(adminId).role()).isEqualTo(Role.ADMIN);
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void lockingTwiceOrUnlockingAnActiveAccountFailsWithoutAuditing() {
        assertThatThrownBy(() -> admin.unlock(adminId, customerId)).extracting("code").isEqualTo("ACCOUNT_NOT_LOCKED");
        admin.lock(adminId, customerId);
        audit.entries.clear();
        assertThatThrownBy(() -> admin.lock(adminId, customerId)).extracting("code").isEqualTo("ACCOUNT_ALREADY_LOCKED");
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void changeRoleUpdatesRoleRevokesTokensAndRecordsOldAndNewRole() {
        auth.login("an@example.com", "matkhau123", null);

        var view = admin.changeRole(adminId, customerId, "SHIPPER");

        assertThat(view.role()).isEqualTo("SHIPPER");
        assertThat(tokens.activeCount(customerId)).isZero();
        assertThat(audit.entries).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("ROLE_CHANGED");
            assertThat(e.payload()).containsEntry("from", "CUSTOMER").containsEntry("to", "SHIPPER");
        });
    }

    @Test
    void changeRoleRejectsInvalidAndUnchangedRoles() {
        assertThatThrownBy(() -> admin.changeRole(adminId, customerId, "BOSS")).extracting("code").isEqualTo("ROLE_INVALID");
        assertThatThrownBy(() -> admin.changeRole(adminId, customerId, "CUSTOMER")).extracting("code").isEqualTo("ACCOUNT_ROLE_UNCHANGED");
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void unknownAccountIsNotFound() {
        var unknown = UUID.randomUUID();
        assertThatThrownBy(() -> admin.get(unknown)).extracting("code").isEqualTo("ACCOUNT_NOT_FOUND");
        assertThatThrownBy(() -> admin.lock(adminId, unknown)).extracting("code").isEqualTo("ACCOUNT_NOT_FOUND");
        assertThatThrownBy(() -> admin.changeRole(adminId, unknown, "SHIPPER")).extracting("code").isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void getReturnsTheAccountView() {
        assertThat(admin.get(customerId)).satisfies(v -> {
            assertThat(v.email()).isEqualTo("an@example.com");
            assertThat(v.role()).isEqualTo("CUSTOMER");
        });
    }
}
