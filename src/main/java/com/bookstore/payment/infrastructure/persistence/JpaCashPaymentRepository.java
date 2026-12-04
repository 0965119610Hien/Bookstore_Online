package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;
import com.bookstore.payment.domain.CashPaymentRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class JpaCashPaymentRepository implements CashPaymentRepository {
    private final CashPaymentJpaRepository jpa;

    JpaCashPaymentRepository(CashPaymentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CashPaymentId nextId() {
        return CashPaymentId.newId();
    }

    @Override
    public Optional<CashPayment> findById(CashPaymentId id) {
        return jpa.findById(id.value()).map(CashPaymentMapper::toDomain);
    }

    @Override
    public Optional<CashPayment> findByOrderId(UUID orderId) {
        return jpa.findByOrderId(orderId).map(CashPaymentMapper::toDomain);
    }

    @Override
    public void save(CashPayment payment) {
        jpa.save(CashPaymentMapper.toEntity(payment)); // version null → persist, ngược lại → merge
    }
}
