package com.bookstore.profile.application;

import com.bookstore.profile.domain.UserProfile;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Hồ sơ kèm sổ địa chỉ (địa chỉ mặc định đứng đầu). */
public record ProfileView(UUID id, UUID accountId, String fullName, String phone, LocalDate birthday,
                          String avatarUrl, List<AddressView> addresses) {

    static ProfileView from(UserProfile p) {
        var addresses = p.addresses().stream()
                .map(AddressView::from)
                .sorted(Comparator.comparing(AddressView::isDefault).reversed()
                        .thenComparing(AddressView::receiverName)
                        .thenComparing(AddressView::id))
                .toList();
        return new ProfileView(p.id(), p.accountId(), p.fullName(), p.phone(), p.birthday(), p.avatarUrl(), addresses);
    }
}
