package com.bookstore.delivery.infrastructure.persistence;

import com.bookstore.delivery.domain.DeliveryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "delivery", name = "deliveries")
class DeliveryJpaEntity {
    @Id
    UUID id;

    @Column(name = "order_id", nullable = false, unique = true)
    UUID orderId;

    @Column(name = "order_no", nullable = false, length = 20)
    String orderNo;

    @Column(name = "shipper_id", nullable = false)
    UUID shipperId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    DeliveryStatus status;

    @Column(name = "receiver_name", nullable = false, length = 150)
    String receiverName;

    @Column(name = "receiver_phone", nullable = false, length = 20)
    String receiverPhone;

    @Column(nullable = false, length = 500)
    String address;

    @Column(name = "cod_amount", nullable = false)
    long codAmount;

    @Column(length = 500)
    String reason;

    @Column(name = "assigned_at", nullable = false)
    Instant assignedAt;

    @Column(name = "picked_up_at")
    Instant pickedUpAt;

    @Column(name = "delivered_at")
    Instant deliveredAt;

    @Column(name = "closed_at")
    Instant closedAt;

    @Version
    Integer version;

    protected DeliveryJpaEntity() {
    }
}
