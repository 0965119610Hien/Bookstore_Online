package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.domain.CashStatus;
import com.bookstore.payment.domain.PaymentMethodType;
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
@Table(schema = "payment", name = "cash_payments")
class CashPaymentJpaEntity {
    @Id
    UUID id;

    @Column(name = "order_id", nullable = false, unique = true)
    UUID orderId;

    @Column(name = "order_no", nullable = false, length = 20)
    String orderNo;

    @Column(nullable = false)
    long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    PaymentMethodType method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    CashStatus status;

    @Column(name = "collected_by")
    UUID collectedBy;

    @Column(name = "collected_at")
    Instant collectedAt;

    @Column(name = "remitted_to")
    UUID remittedTo;

    @Column(name = "remitted_at")
    Instant remittedAt;

    @Column(name = "voided_at")
    Instant voidedAt;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Version
    Integer version;

    protected CashPaymentJpaEntity() {
    }
}
