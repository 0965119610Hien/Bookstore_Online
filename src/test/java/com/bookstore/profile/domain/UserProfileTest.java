package com.bookstore.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserProfileTest {
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant T1 = Instant.parse("2026-01-02T00:00:00Z");

    private static UserProfile newProfile() {
        return UserProfile.create(UUID.randomUUID(), UUID.randomUUID(), " Nguyễn An ", T0);
    }

    private static UUID add(UserProfile p, String name, boolean makeDefault) {
        return p.addAddress(UUID.randomUUID(), name, "0901234567", "Đà Nẵng", "Hải Châu", "Thạch Thang", "1 Lê Lợi",
                makeDefault, T1).id();
    }

    private static long defaults(UserProfile p) {
        return p.addresses().stream().filter(Address::isDefault).count();
    }

    @Test
    void createTrimsNameAndStartsEmpty() {
        var p = newProfile();
        assertThat(p.fullName()).isEqualTo("Nguyễn An");
        assertThat(p.addresses()).isEmpty();
        assertThat(p.version()).isNull();
        assertThat(p.phone()).isNull();
    }

    @Test
    void createRejectsBlankOrTooLongName() {
        assertThatThrownBy(() -> UserProfile.create(UUID.randomUUID(), UUID.randomUUID(), " ", T0))
                .extracting("code").isEqualTo("PROFILE_FULL_NAME_INVALID");
        assertThatThrownBy(() -> UserProfile.create(UUID.randomUUID(), UUID.randomUUID(), "x".repeat(151), T0))
                .extracting("code").isEqualTo("PROFILE_FULL_NAME_INVALID");
    }

    @Test
    void updateInfoChangesFieldsAndTurnsBlankIntoNull() {
        var p = newProfile();

        p.updateInfo("An Nguyễn", " 0901234567 ", LocalDate.of(2000, 5, 20), "http://x/a.png", T1);
        assertThat(p.fullName()).isEqualTo("An Nguyễn");
        assertThat(p.phone()).isEqualTo("0901234567");
        assertThat(p.birthday()).isEqualTo(LocalDate.of(2000, 5, 20));
        assertThat(p.avatarUrl()).isEqualTo("http://x/a.png");
        assertThat(p.updatedAt()).isEqualTo(T1);

        p.updateInfo("An Nguyễn", "  ", null, "", T1);
        assertThat(p.phone()).isNull();
        assertThat(p.birthday()).isNull();
        assertThat(p.avatarUrl()).isNull();
    }

    @Test
    void updateInfoRejectsFutureBirthdayAndBlankName() {
        var p = newProfile();
        assertThatThrownBy(() -> p.updateInfo("An", null, LocalDate.of(2026, 1, 3), null, T1))
                .extracting("code").isEqualTo("PROFILE_BIRTHDAY_INVALID");
        assertThatThrownBy(() -> p.updateInfo(" ", null, null, null, T1))
                .extracting("code").isEqualTo("PROFILE_FULL_NAME_INVALID");
        assertThat(p.fullName()).isEqualTo("Nguyễn An");
    }

    @Test
    void firstAddressIsAlwaysDefaultLaterOnesOnlyOnRequest() {
        var p = newProfile();

        var first = add(p, "Nhà", false);
        var second = add(p, "Công ty", false);

        assertThat(p.findAddress(first)).get().extracting(Address::isDefault).isEqualTo(true);
        assertThat(p.findAddress(second)).get().extracting(Address::isDefault).isEqualTo(false);
        assertThat(defaults(p)).isEqualTo(1);
    }

    @Test
    void addingAnAddressAsDefaultMovesTheDefault() {
        var p = newProfile();
        var first = add(p, "Nhà", false);

        var second = add(p, "Công ty", true);

        assertThat(p.findAddress(first).orElseThrow().isDefault()).isFalse();
        assertThat(p.findAddress(second).orElseThrow().isDefault()).isTrue();
        assertThat(defaults(p)).isEqualTo(1);
    }

    @Test
    void setDefaultKeepsExactlyOneDefault() {
        var p = newProfile();
        var first = add(p, "Nhà", false);
        var second = add(p, "Công ty", false);

        p.setDefaultAddress(second, T1);

        assertThat(p.findAddress(first).orElseThrow().isDefault()).isFalse();
        assertThat(p.findAddress(second).orElseThrow().isDefault()).isTrue();
        assertThat(defaults(p)).isEqualTo(1);
    }

    @Test
    void removingTheDefaultPromotesAnotherAddress() {
        var p = newProfile();
        var first = add(p, "Nhà", false);
        var second = add(p, "Công ty", false);

        p.removeAddress(first, T1);

        assertThat(p.addresses()).hasSize(1);
        assertThat(p.findAddress(second).orElseThrow().isDefault()).isTrue();
    }

    @Test
    void removingANonDefaultAddressKeepsTheDefaultAndRemovingTheLastLeavesNone() {
        var p = newProfile();
        var first = add(p, "Nhà", false);
        var second = add(p, "Công ty", false);

        p.removeAddress(second, T1);
        assertThat(p.findAddress(first).orElseThrow().isDefault()).isTrue();

        p.removeAddress(first, T1);
        assertThat(p.addresses()).isEmpty();
    }

    @Test
    void updateAddressChangesDetailsButNotTheDefaultFlag() {
        var p = newProfile();
        var id = add(p, "Nhà", false);

        p.updateAddress(id, "Nhà mới", "0912345678", "Huế", "TP Huế", "Phú Hội", "2 Hùng Vương", T1);

        var a = p.findAddress(id).orElseThrow();
        assertThat(a.receiverName()).isEqualTo("Nhà mới");
        assertThat(a.province()).isEqualTo("Huế");
        assertThat(a.isDefault()).isTrue();
        assertThat(p.updatedAt()).isEqualTo(T1);
    }

    @Test
    void unknownAddressIsNotFoundForUpdateRemoveAndSetDefault() {
        var p = newProfile();
        var unknown = UUID.randomUUID();
        assertThatThrownBy(() -> p.updateAddress(unknown, "a", "0901234567", "p", "d", "w", "s", T1))
                .extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
        assertThatThrownBy(() -> p.removeAddress(unknown, T1)).extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
        assertThatThrownBy(() -> p.setDefaultAddress(unknown, T1)).extracting("code").isEqualTo("ADDRESS_NOT_FOUND");
    }

    @Test
    void addressBookIsLimitedToTenEntries() {
        var p = newProfile();
        for (int i = 0; i < UserProfile.MAX_ADDRESSES; i++) {
            add(p, "Địa chỉ " + i, false);
        }
        assertThatThrownBy(() -> add(p, "Thừa", false)).extracting("code").isEqualTo("ADDRESS_LIMIT_REACHED");
        assertThat(p.addresses()).hasSize(10);
    }

    @Test
    void addressFieldsAreRequiredAndLimited() {
        var p = newProfile();
        var id = UUID.randomUUID();
        assertThatThrownBy(() -> p.addAddress(id, " ", "0901234567", "p", "d", "w", "s", false, T1))
                .extracting("code").isEqualTo("ADDRESS_INVALID");
        assertThatThrownBy(() -> p.addAddress(id, "a", "0901234567", null, "d", "w", "s", false, T1))
                .extracting("code").isEqualTo("ADDRESS_INVALID");
        assertThatThrownBy(() -> p.addAddress(id, "a", "0901234567", "p", "d", "w", "x".repeat(256), false, T1))
                .extracting("code").isEqualTo("ADDRESS_INVALID");
        assertThat(p.addresses()).isEmpty();
    }

    @Test
    void addressesListIsReadOnly() {
        var p = newProfile();
        add(p, "Nhà", false);
        assertThatThrownBy(() -> p.addresses().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
