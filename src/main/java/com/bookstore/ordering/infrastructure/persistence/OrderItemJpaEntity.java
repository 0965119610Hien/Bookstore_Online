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
@Table(schema = "ordering", name = "order_items")
class OrderItemJpaEntity {
    @Id
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    OrderJpaEntity order;

    @Column(name = "book_id", nullable = false)
    UUID bookId;

    @Column(name = "title_snapshot", nullable = false)
    String titleSnapshot;

    @Column(name = "unit_price", nullable = false)
    long unitPrice;

    @Column(nullable = false)
    int quantity;

    @Column(name = "line_total", nullable = false)
    long lineTotal;

    protected OrderItemJpaEntity() {
    }
}
