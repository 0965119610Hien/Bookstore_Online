package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.order.ActorRole;
import com.bookstore.ordering.domain.order.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "ordering", name = "order_status_history")
class OrderStatusHistoryJpaEntity {
    @Id
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    OrderJpaEntity order;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20)
    OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    OrderStatus toStatus;

    @Column(name = "actor_id")
    UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 20)
    ActorRole actorRole;

    @Column(length = 500)
    String reason;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    protected OrderStatusHistoryJpaEntity() {
    }
}
