package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;

/** Chép qua lại giữa domain {@link CashPayment} và entity JPA. */
final class CashPaymentMapper {
    private CashPaymentMapper() {
    }

    static CashPayment toDomain(CashPaymentJpaEntity e) {
        return CashPayment.restore(new CashPaymentId(e.id), e.orderId, e.orderNo, e.amount, e.method, e.status,
                e.collectedBy, e.collectedAt, e.remittedTo, e.remittedAt, e.voidedAt, e.createdAt, e.version);
    }

    static CashPaymentJpaEntity toEntity(CashPayment p) {
        var e = new CashPaymentJpaEntity();
        e.id = p.id().value();
        e.orderId = p.orderId();
        e.orderNo = p.orderNo();
        e.amount = p.amount();
        e.method = p.method();
        e.status = p.status();
        e.collectedBy = p.collectedBy();
        e.collectedAt = p.collectedAt();
        e.remittedTo = p.remittedTo();
        e.remittedAt = p.remittedAt();
        e.voidedAt = p.voidedAt();
        e.createdAt = p.createdAt();
        e.version = p.version(); // giữ version để optimistic lock hoạt động
        return e;
    }
}
