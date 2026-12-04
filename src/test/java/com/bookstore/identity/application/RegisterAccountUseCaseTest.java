package com.bookstore.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.AccountRegistered;
import com.bookstore.identity.application.IdentityFakes.FakeHasher;
import com.bookstore.identity.application.IdentityFakes.InMemoryAccounts;
import com.bookstore.testsupport.MutableClock;
import com.bookstore.testsupport.RecordingAuditLogger;
import com.bookstore.testsupport.RecordingEventPublisher;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RegisterAccountUseCaseTest {
    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final RecordingAuditLogger audit = new RecordingAuditLogger();
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private RegisterAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new RegisterAccountUseCase(accounts, new FakeHasher(), events, audit, clock);
    }

    @Test
    void selfRegistrationSavesAccountHashesPasswordPublishesEventAndAudits() {
        var view = useCase.handle(new RegisterAccountCommand("An@Example.com", "matkhau123", "Nguyễn An", "CUSTOMER", null));

        assertThat(view.email()).isEqualTo("an@example.com");
        assertThat(view.role()).isEqualTo("CUSTOMER");
        assertThat(view.status()).isEqualTo("ACTIVE");
        var saved = accounts.byId.get(view.id());
        assertThat(saved.passwordHash()).isEqualTo("hash:matkhau123").doesNotContain("Nguyễn");
        assertThat(events.events).singleElement().isEqualTo(
                new AccountRegistered(view.id(), "an@example.com", "Nguyễn An", clock.instant()));
        assertThat(audit.entries).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("ACCOUNT_REGISTERED");
            assertThat(e.actorId()).isNull();
            assertThat(e.entityId()).isEqualTo(view.id().toString());
        });
    }

    @Test
    void adminCreatedAccountRecordsTheActor() {
        var admin = UUID.randomUUID();

        useCase.handle(new RegisterAccountCommand("ship@example.com", "matkhau123", "Shipper", "SHIPPER", admin));

        assertThat(audit.entries).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("ACCOUNT_CREATED");
            assertThat(e.actorId()).isEqualTo(admin);
            assertThat(e.payload()).containsEntry("role", "SHIPPER");
        });
    }

    @Test
    void duplicateEmailIgnoringCaseIsRejectedWithoutSideEffects() {
        useCase.handle(new RegisterAccountCommand("an@example.com", "matkhau123", "An", "CUSTOMER", null));
        events.events.clear();
        audit.entries.clear();

        assertThatThrownBy(() -> useCase.handle(new RegisterAccountCommand(" AN@example.com ", "matkhau123", "An 2", "CUSTOMER", null)))
                .extracting("code").isEqualTo("ACCOUNT_EMAIL_TAKEN");

        assertThat(accounts.byId).hasSize(1);
        assertThat(events.events).isEmpty();
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void weakPasswordInvalidRoleAndInvalidEmailAreRejected() {
        assertThatThrownBy(() -> useCase.handle(new RegisterAccountCommand("a@b.vn", "abcdefgh", "An", "CUSTOMER", null)))
                .extracting("code").isEqualTo("PASSWORD_WEAK");
        assertThatThrownBy(() -> useCase.handle(new RegisterAccountCommand("a@b.vn", "matkhau123", "An", "BOSS", null)))
                .extracting("code").isEqualTo("ROLE_INVALID");
        assertThatThrownBy(() -> useCase.handle(new RegisterAccountCommand("khong-hop-le", "matkhau123", "An", "CUSTOMER", null)))
                .extracting("code").isEqualTo("ACCOUNT_EMAIL_INVALID");
        assertThat(accounts.byId).isEmpty();
    }
}
