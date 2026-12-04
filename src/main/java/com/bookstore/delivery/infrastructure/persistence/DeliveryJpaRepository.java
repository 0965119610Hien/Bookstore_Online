package com.bookstore.delivery.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface DeliveryJpaRepository extends JpaRepository<DeliveryJpaEntity, UUID> {

    Optional<DeliveryJpaEntity> findByOrderId(UUID orderId);
}
