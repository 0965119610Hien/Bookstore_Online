package com.bookstore.payment.application;

import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;
import com.bookstore.payment.domain.CashPaymentRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Kho trong bộ nhớ, lưu bản sao (giống DB): sửa đối tượng đã đọc mà không save thì kho không đổi. */
final class InMemoryCashPayments implements CashPaymentRepository {
    final Map<UUID, CashPayment> byId = new LinkedHashMap<>();
    int saves;

    @Override
    public CashPaymentId nextId() {
        return CashPaymentId.newId();
    }

    @Override
    public Optional<CashPayment> findById(CashPaymentId id) {
        return Optional.ofNullable(byId.get(id.value())).map(p -> copy(p, p.version()));
    }

    @Override
    public Optional<CashPayment> findByOrderId(UUID orderId) {
        return byId.values().stream().filter(p -> p.orderId().equals(orderId)).findFirst()
                .map(p -> copy(p, p.version()));
    }

    @Override
    public void save(CashPayment payment) {
        saves++;
        byId.put(payment.id().value(), copy(payment, payment.version() == null ? 0 : payment.version() + 1));
    }

    CashPayment get(UUID id) {
        return byId.get(id);
    }

    private static CashPayment copy(CashPayment p, Integer version) {
        return CashPayment.restore(p.id(), p.orderId(), p.orderNo(), p.amount(), p.method(), p.status(),
                p.collectedBy(), p.collectedAt(), p.remittedTo(), p.remittedAt(), p.voidedAt(), p.createdAt(), version);
    }
}
