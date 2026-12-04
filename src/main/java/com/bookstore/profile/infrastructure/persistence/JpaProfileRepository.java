package com.bookstore.profile.infrastructure.persistence;

import com.bookstore.profile.domain.ProfileRepository;
import com.bookstore.profile.domain.UserProfile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaProfileRepository implements ProfileRepository {
    private final UserProfileJpaRepository jpa;

    JpaProfileRepository(UserProfileJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }

    @Override
    public Optional<UserProfile> findByAccountId(UUID accountId) {
        return jpa.findByAccountId(accountId).map(ProfileMapper::toDomain);
    }

    @Override
    public void save(UserProfile profile) {
        if (profile.version() != null) {   // hồ sơ đã có trong DB
            jpa.clearDefaults(profile.id());
        }
        jpa.save(ProfileMapper.toEntity(profile));
    }
}
