package com.bookstore.delivery.domain;

import java.util.Objects;
import java.util.UUID;

public record DeliveryId(UUID value) {
    public DeliveryId {
        Objects.requireNonNull(value, "DeliveryId");
    }

    public static DeliveryId newId() {
        return new DeliveryId(UUID.randomUUID());
    }
}
