package com.bookstore.profile.application;

import com.bookstore.profile.AddressQueryPort;
import com.bookstore.profile.AddressSnapshot;
import com.bookstore.profile.domain.ProfileRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt cổng công khai AddressQueryPort cho ordering. */
@Service
public class AddressQueryService implements AddressQueryPort {
    private final ProfileRepository profiles;

    public AddressQueryService(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AddressSnapshot> findAddress(UUID accountId, UUID addressId) {
        if (accountId == null || addressId == null) {
            return Optional.empty();
        }
        return profiles.findByAccountId(accountId)
                .flatMap(p -> p.findAddress(addressId))
                .map(a -> new AddressSnapshot(a.id(), a.receiverName(), a.receiverPhone(), a.province(),
                        a.district(), a.ward(), a.street()));
    }
}
