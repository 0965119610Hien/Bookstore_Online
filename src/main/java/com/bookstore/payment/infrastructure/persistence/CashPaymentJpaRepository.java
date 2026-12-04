package com.bookstore.payment.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface CashPaymentJpaRepository extends JpaRepository<CashPaymentJpaEntity, UUID> {

    Optional<CashPaymentJpaEntity> findByOrderId(UUID orderId);
}
