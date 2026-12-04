package com.bookstore.profile.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookstore.identity.AccountRegistered;
import com.bookstore.profile.AddressSnapshot;
import com.bookstore.profile.domain.ProfileRepository;
import com.bookstore.profile.domain.UserProfile;
import com.bookstore.testsupport.MutableClock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProfileServiceTest {

    static final class InMemoryProfiles implements ProfileRepository {
        final Map<UUID, UserProfile> byAccount = new HashMap<>();
        @Override public UUID nextId() { return UUID.randomUUID(); }
        @Override public Optional<UserProfile> findByAccountId(UUID accountId) { return Optional.ofNullable(byAccount.get(accountId)); }
        @Override public void save(UserProfile profile) { byAccount.put(profile.accountId(), profile); }
    }

    private final InMemoryProfiles profiles = new InMemoryProfiles();
    private final MutableClock clock = MutableClock.at("2026-01-01T00:00:00Z");
    private ProfileService service;
    private CreateProfileOnAccountRegistered listener;
    private AddressQueryService addressQuery;
    private UUID me;
    private UUID other;

    private static AddressCommand address(String name, boolean makeDefault) {
        return new AddressCommand(name, "0901234567", "Đà Nẵng", "Hải Châu", "Thạch Thang", "1 Lê Lợi", makeDefault);
    }

    @BeforeEach
    void setUp() {
        service = new ProfileService(profiles, clock);
        listener = new CreateProfileOnAccountRegistered(profiles);
        addressQuery = new AddressQueryService(profiles);
        me = UUID.randomUUID();
        other = UUID.randomUUID();
        listener.on(new AccountRegistered(me, "me@example.com", "Tôi", clock.instant()));
        listener.on(new AccountRegistered(other, "other@example.com", "Người khác", clock.instant()));
    }

    @Test
    void listenerCreatesProfileWithTheRegisteredName() {
        var view = service.get(me);
        assertThat(view.fullName()).isEqualTo("Tôi");
        assertThat(view.accountId()).isEqualTo(me);
        assertThat(view.addresses()).isEmpty();
    }

    @Test
    void listenerIsIdempotentWhenTheEventIsReplayed() {
        service.update(me, new UpdateProfileCommand("Tên đã đổi", null, null, null));

        listener.on(new AccountRegistered(me, "me@example.com", "Tôi", clock.instant()));

        assertThat(service.get(me).fullName()).isEqualTo("Tên đã đổi");
        assertThat(profiles.byAccount).hasSize(2);
    }

    @Test
    void getFailsWhenTheProfileDoesNotExist() {
        assertThatThrownBy(() -> service.get(UUID.randomUUID())).extracting("code").isEqualTo("PROFILE_NOT_FOUND");
    }

    @Test
    void updateChangesOnlyMyProfile() {
        var view = service.update(me, new UpdateProfileCommand("Tôi Mới", "0901234567", LocalDate.of(2000, 1, 1), null));

        assertThat(view.fullName()).isEqualTo("Tôi Mới");
        assertThat(view.phone()).isEqualTo("0901234567");
        assertThat(service.get(other).fullName()).isEqualTo("Người khác");
    }

    @Test
    void addAddressMakesTheFirstOneDefaultAndShowsDefaultFirst() {
        var first = service.addAddress(me, address("Nhà", false));
        var second = service.addAddress(me, address("Công ty", false));

        assertThat(first.isDefault()).isTrue();
        assertThat(second.isDefault()).isFalse();
        assertThat(service.get(me).addresses()).extracting(AddressView::id).containsExactly(first.id(), second.id());
    }

    @Test
    void setDefaultSwitchesAndPutsItFirst() {
        var first = service.addAddress(me, address("Nhà", false));
        var second = service.addAddress(me, address("Công ty", false));

        var view = service.setDefaultAddress(me, second.id());

        assertThat(view.addresses()).extracting(AddressView::id).containsExactly(second.id(), first.id());
        assertThat(view.addresses()).extracting(AddressView::isDefault).containsExactly(true, false);
    }

    @Test
    void updateAndDeleteAddress() {
        var a = service.addAddress(me, address("Nhà", false));
        var b = service.addAddress(me, address("Công ty", false));

        var updated = service.updateAddress(me, b.id(), address("Văn phòng", false));
        assertThat(updated.addresses()).extracting(AddressView::receiverName).contains("Văn phòng");

        service.deleteAddress(me, a.id());
        var after = service.get(me);
        assertThat(after.addresses()).singleElement().satisfies(x -> {
            assertThat(x.id()).isEqualTo(b.id());
            assertThat(x.isDefault()).isTrue();
        });
    }

    @Test
    void anotherUsersAddressBehavesAsIfItDoesNotExist() {
        var mine = service.addAddress(me, address("Nhà", false));

        assertThatThrownBy(() -> service.updateAddress(other, mine.id(), address("Hack", false)))
                .extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
        assertThatThrownBy(() -> service.setDefaultAddress(other, mine.id())).extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
        assertThatThrownBy(() -> service.deleteAddress(other, mine.id())).extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
        assertThat(service.get(me).addresses()).hasSize(1);
    }

    @Test
    void addressQueryPortReturnsASnapshotOnlyToTheOwner() {
        var mine = service.addAddress(me, address("Nhà", false));

        assertThat(addressQuery.findAddress(me, mine.id())).contains(new AddressSnapshot(
                mine.id(), "Nhà", "0901234567", "Đà Nẵng", "Hải Châu", "Thạch Thang", "1 Lê Lợi"));
        assertThat(addressQuery.findAddress(other, mine.id())).isEmpty();
        assertThat(addressQuery.findAddress(me, UUID.randomUUID())).isEmpty();
        assertThat(addressQuery.findAddress(UUID.randomUUID(), mine.id())).isEmpty();
        assertThat(addressQuery.findAddress(null, mine.id())).isEmpty();
        assertThat(addressQuery.findAddress(me, null)).isEmpty();
    }

    @Test
    void snapshotIsNotAffectedByLaterEditsOfTheAddressBook() {
        var mine = service.addAddress(me, address("Nhà", false));
        var snapshot = addressQuery.findAddress(me, mine.id()).orElseThrow();

        service.updateAddress(me, mine.id(), address("Đã sửa", false));

        assertThat(snapshot.receiverName()).isEqualTo("Nhà");
    }
}
