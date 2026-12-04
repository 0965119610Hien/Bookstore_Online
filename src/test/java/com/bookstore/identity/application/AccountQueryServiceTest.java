package com.bookstore.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookstore.identity.ShipperSnapshot;
import com.bookstore.identity.application.IdentityFakes.FakeHasher;
import com.bookstore.identity.application.IdentityFakes.InMemoryAccounts;
import com.bookstore.testsupport.MutableClock;
import com.bookstore.testsupport.RecordingAuditLogger;
import com.bookstore.testsupport.RecordingEventPublisher;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountQueryServiceTest {
    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private RegisterAccountUseCase register;
    private AccountQueryService query;

    @BeforeEach
    void setUp() {
        register = new RegisterAccountUseCase(accounts, new FakeHasher(), new RecordingEventPublisher(), new RecordingAuditLogger(), clock);
        query = new AccountQueryService(accounts);
    }

    private UUID create(String email, String role) {
        return register.handle(new RegisterAccountCommand(email, "matkhau123", "Ten", role, null)).id();
    }

    @Test
    void onlyAnActiveShipperQualifies() {
        var shipper = create("ship@example.com", "SHIPPER");
        var customer = create("an@example.com", "CUSTOMER");
        var lockedShipper = create("locked@example.com", "SHIPPER");
        accounts.byId.get(lockedShipper).lock(clock.instant());

        assertThat(query.isActiveShipper(shipper)).isTrue();
        assertThat(query.isActiveShipper(customer)).isFalse();
        assertThat(query.isActiveShipper(lockedShipper)).isFalse();
        assertThat(query.isActiveShipper(UUID.randomUUID())).isFalse();
        assertThat(query.isActiveShipper(null)).isFalse();
    }

    @Test
    void listShippersReturnsActiveShippersSortedByEmail() {
        var b = create("b@example.com", "SHIPPER");
        var a = create("a@example.com", "SHIPPER");
        var locked = create("c@example.com", "SHIPPER");
        accounts.byId.get(locked).lock(clock.instant());
        create("sales@example.com", "SALES_STAFF");

        assertThat(query.listShippers()).containsExactly(
                new ShipperSnapshot(a, "a@example.com"),
                new ShipperSnapshot(b, "b@example.com"));
    }

    @Test
    void listShippersIsEmptyWhenThereAreNone() {
        assertThat(query.listShippers()).isEmpty();
    }
}
