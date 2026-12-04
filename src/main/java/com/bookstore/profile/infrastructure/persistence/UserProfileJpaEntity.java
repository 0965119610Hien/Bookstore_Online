package com.bookstore.profile.infrastructure.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(schema = "profile", name = "user_profiles")
class UserProfileJpaEntity {
    @Id UUID id;
    @Column(name = "account_id", nullable = false) UUID accountId;
    @Column(name = "full_name", nullable = false) String fullName;
    String phone;
    LocalDate birthday;
    @Column(name = "avatar_url") String avatarUrl;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(name = "updated_at", nullable = false) Instant updatedAt;
    @Version Integer version;

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    List<AddressJpaEntity> addresses = new ArrayList<>();

    protected UserProfileJpaEntity() {}
}
