package com.bookstore.payment.domain;

import java.util.Objects;
import java.util.UUID;

public record CashPaymentId(UUID value) {
    public CashPaymentId {
        Objects.requireNonNull(value, "CashPaymentId");
    }

    public static CashPaymentId newId() {
        return new CashPaymentId(UUID.randomUUID());
    }
}
