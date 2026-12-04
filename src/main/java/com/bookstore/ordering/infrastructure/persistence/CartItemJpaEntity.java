package com.bookstore.ordering.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(schema = "ordering", name = "cart_items")
class CartItemJpaEntity {
    @Id
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false)
    CartJpaEntity cart;

    @Column(name = "book_id", nullable = false)
    UUID bookId;

    @Column(nullable = false)
    int quantity;

    protected CartItemJpaEntity() {
    }

    CartItemJpaEntity(UUID id, CartJpaEntity cart, UUID bookId, int quantity) {
        this.id = id;
        this.cart = cart;
        this.bookId = bookId;
        this.quantity = quantity;
    }
}
