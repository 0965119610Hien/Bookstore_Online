package com.bookstore.profile.infrastructure.persistence;

import com.bookstore.profile.domain.Address;
import com.bookstore.profile.domain.UserProfile;

/** Domain ⇄ entity JPA cho profile. */
final class ProfileMapper {
    private ProfileMapper() {}

    static UserProfile toDomain(UserProfileJpaEntity e) {
        var addresses = e.addresses.stream()
                .map(a -> new Address(a.id, a.receiverName, a.receiverPhone, a.province, a.district, a.ward, a.street,
                        a.defaultAddress))
                .toList();
        return UserProfile.restore(e.id, e.accountId, e.fullName, e.phone, e.birthday, e.avatarUrl, addresses,
                e.createdAt, e.updatedAt, e.version);
    }

    static UserProfileJpaEntity toEntity(UserProfile p) {
        var e = new UserProfileJpaEntity();
        e.id = p.id();
        e.accountId = p.accountId();
        e.fullName = p.fullName();
        e.phone = p.phone();
        e.birthday = p.birthday();
        e.avatarUrl = p.avatarUrl();
        e.createdAt = p.createdAt();
        e.updatedAt = p.updatedAt();
        e.version = p.version();
        for (var a : p.addresses()) {
            var item = new AddressJpaEntity();
            item.id = a.id();
            item.profile = e;
            item.receiverName = a.receiverName();
            item.receiverPhone = a.receiverPhone();
            item.province = a.province();
            item.district = a.district();
            item.ward = a.ward();
            item.street = a.street();
            item.defaultAddress = a.isDefault();
            e.addresses.add(item);
        }
        return e;
    }
}
