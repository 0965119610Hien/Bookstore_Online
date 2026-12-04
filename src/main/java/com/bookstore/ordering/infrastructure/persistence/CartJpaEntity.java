package com.bookstore.ordering.infrastructure.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(schema = "ordering", name = "carts")
class CartJpaEntity {
    @Id
    UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    UUID userId;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    @Version
    Integer version;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    List<CartItemJpaEntity> items = new ArrayList<>();

    protected CartJpaEntity() {
    }

    CartJpaEntity(UUID id) {
        this.id = id;
    }
}
