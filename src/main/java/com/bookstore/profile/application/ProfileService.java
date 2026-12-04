package com.bookstore.profile.application;

import com.bookstore.profile.domain.ProfileRepository;
import com.bookstore.profile.domain.UserProfile;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hồ sơ và sổ địa chỉ của chính người dùng. Mọi hàm nhận `accountId` lấy từ CurrentUser (JWT),
 * nên người dùng chỉ thao tác được trên hồ sơ của mình; địa chỉ của người khác coi như không tồn tại.
 */
@Service
public class ProfileService {
    private final ProfileRepository profiles;
    private final Clock clock;

    public ProfileService(ProfileRepository profiles, Clock clock) {
        this.profiles = profiles;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ProfileView get(UUID accountId) {
        return ProfileView.from(load(accountId));
    }

    @Transactional
    public ProfileView update(UUID accountId, UpdateProfileCommand cmd) {
        var profile = load(accountId);
        profile.updateInfo(cmd.fullName(), cmd.phone(), cmd.birthday(), cmd.avatarUrl(), clock.instant());
        profiles.save(profile);
        return ProfileView.from(profile);
    }

    @Transactional
    public AddressView addAddress(UUID accountId, AddressCommand cmd) {
        var profile = load(accountId);
        var address = profile.addAddress(UUID.randomUUID(), cmd.receiverName(), cmd.receiverPhone(), cmd.province(),
                cmd.district(), cmd.ward(), cmd.street(), cmd.makeDefault(), clock.instant());
        profiles.save(profile);
        return AddressView.from(address);
    }

    @Transactional
    public ProfileView updateAddress(UUID accountId, UUID addressId, AddressCommand cmd) {
        var profile = load(accountId);
        profile.updateAddress(addressId, cmd.receiverName(), cmd.receiverPhone(), cmd.province(), cmd.district(),
                cmd.ward(), cmd.street(), clock.instant());
        profiles.save(profile);
        return ProfileView.from(profile);
    }

    @Transactional
    public ProfileView setDefaultAddress(UUID accountId, UUID addressId) {
        var profile = load(accountId);
        profile.setDefaultAddress(addressId, clock.instant());
        profiles.save(profile);
        return ProfileView.from(profile);
    }

    @Transactional
    public void deleteAddress(UUID accountId, UUID addressId) {
        var profile = load(accountId);
        profile.removeAddress(addressId, clock.instant());
        profiles.save(profile);
    }

    private UserProfile load(UUID accountId) {
        return profiles.findByAccountId(accountId)
                .orElseThrow(() -> new DomainException("PROFILE_NOT_FOUND", "Không tìm thấy hồ sơ"));
    }
}
