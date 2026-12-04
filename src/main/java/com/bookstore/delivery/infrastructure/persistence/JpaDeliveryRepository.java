package com.bookstore.delivery.infrastructure.persistence;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;
import com.bookstore.delivery.domain.DeliveryRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class JpaDeliveryRepository implements DeliveryRepository {
    private final DeliveryJpaRepository jpa;

    JpaDeliveryRepository(DeliveryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public DeliveryId nextId() {
        return DeliveryId.newId();
    }

    @Override
    public Optional<Delivery> findById(DeliveryId id) {
        return jpa.findById(id.value()).map(DeliveryMapper::toDomain);
    }

    @Override
    public Optional<Delivery> findByOrderId(UUID orderId) {
        return jpa.findByOrderId(orderId).map(DeliveryMapper::toDomain);
    }

    @Override
    public void save(Delivery delivery) {
        jpa.save(DeliveryMapper.toEntity(delivery)); // version null → persist, ngược lại → merge
    }
}
