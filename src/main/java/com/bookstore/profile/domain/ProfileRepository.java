package com.bookstore.profile.domain;

import java.util.Optional;
import java.util.UUID;

public interface ProfileRepository {
    UUID nextId();

    Optional<UserProfile> findByAccountId(UUID accountId);

    void save(UserProfile profile);
}
