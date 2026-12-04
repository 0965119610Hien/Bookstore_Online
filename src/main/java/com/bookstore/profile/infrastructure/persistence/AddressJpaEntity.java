package com.bookstore.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(schema = "profile", name = "addresses")
class AddressJpaEntity {
    @Id UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    UserProfileJpaEntity profile;

    @Column(name = "receiver_name", nullable = false) String receiverName;
    @Column(name = "receiver_phone", nullable = false) String receiverPhone;
    @Column(nullable = false) String province;
    @Column(nullable = false) String district;
    @Column(nullable = false) String ward;
    @Column(nullable = false) String street;
    @Column(name = "is_default", nullable = false) boolean defaultAddress;

    protected AddressJpaEntity() {}
}
