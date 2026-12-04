package com.bookstore.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.AccountRegistered;
import com.bookstore.shared.domain.DomainException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant T1 = Instant.parse("2026-01-02T00:00:00Z");

    private static Account newAccount() {
        return Account.register(UUID.randomUUID(), "  An.Nguyen@Example.COM ", "hash", Role.CUSTOMER, " Nguyễn An ", T0);
    }

    @Test
    void registerNormalizesEmailStartsActiveAndEmitsEvent() {
        var account = newAccount();

        assertThat(account.email()).isEqualTo("an.nguyen@example.com");
        assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.role()).isEqualTo(Role.CUSTOMER);
        assertThat(account.version()).isNull();
        var events = account.pullEvents();
        assertThat(events).singleElement().isEqualTo(
                new AccountRegistered(account.id(), "an.nguyen@example.com", "Nguyễn An", T0));
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void registerRejectsInvalidInput() {
        var id = UUID.randomUUID();
        assertThatThrownBy(() -> Account.register(id, "khong-phai-email", "h", Role.CUSTOMER, "An", T0))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("ACCOUNT_EMAIL_INVALID");
        assertThatThrownBy(() -> Account.register(id, "a@b.vn", " ", Role.CUSTOMER, "An", T0))
                .extracting("code").isEqualTo("ACCOUNT_PASSWORD_REQUIRED");
        assertThatThrownBy(() -> Account.register(id, "a@b.vn", "h", null, "An", T0))
                .extracting("code").isEqualTo("ROLE_INVALID");
        assertThatThrownBy(() -> Account.register(id, "a@b.vn", "h", Role.CUSTOMER, "  ", T0))
                .extracting("code").isEqualTo("ACCOUNT_FULL_NAME_INVALID");
        assertThatThrownBy(() -> Account.register(id, "a@b.vn", "h", Role.CUSTOMER, "x".repeat(151), T0))
                .extracting("code").isEqualTo("ACCOUNT_FULL_NAME_INVALID");
    }

    @Test
    void restoreDoesNotEmitEvents() {
        var account = Account.restore(UUID.randomUUID(), "a@b.vn", "h", Role.ADMIN, AccountStatus.LOCKED, T0, T0, 3);
        assertThat(account.pullEvents()).isEmpty();
        assertThat(account.version()).isEqualTo(3);
    }

    @Test
    void lockAndUnlockToggleStatusAndRejectRepeats() {
        var account = newAccount();

        account.lock(T1);
        assertThat(account.status()).isEqualTo(AccountStatus.LOCKED);
        assertThat(account.isActive()).isFalse();
        assertThat(account.updatedAt()).isEqualTo(T1);
        assertThatThrownBy(() -> account.lock(T1)).extracting("code").isEqualTo("ACCOUNT_ALREADY_LOCKED");

        account.unlock(T1);
        assertThat(account.isActive()).isTrue();
        assertThatThrownBy(() -> account.unlock(T1)).extracting("code").isEqualTo("ACCOUNT_NOT_LOCKED");
    }

    @Test
    void changeRoleUpdatesRoleAndRejectsSameOrNullRole() {
        var account = newAccount();

        account.changeRole(Role.SHIPPER, T1);
        assertThat(account.role()).isEqualTo(Role.SHIPPER);
        assertThatThrownBy(() -> account.changeRole(Role.SHIPPER, T1)).extracting("code").isEqualTo("ACCOUNT_ROLE_UNCHANGED");
        assertThatThrownBy(() -> account.changeRole(null, T1)).extracting("code").isEqualTo("ROLE_INVALID");
    }

    @Test
    void roleAndStatusParsing() {
        assertThat(Role.parse("SALES_STAFF")).isEqualTo(Role.SALES_STAFF);
        assertThatThrownBy(() -> Role.parse("BOSS")).extracting("code").isEqualTo("ROLE_INVALID");
        assertThatThrownBy(() -> Role.parse(null)).extracting("code").isEqualTo("ROLE_INVALID");
        assertThat(AccountStatus.parse("LOCKED")).isEqualTo(AccountStatus.LOCKED);
        assertThatThrownBy(() -> AccountStatus.parse("x")).extracting("code").isEqualTo("ACCOUNT_STATUS_INVALID");
    }
}
