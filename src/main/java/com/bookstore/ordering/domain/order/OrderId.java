package com.bookstore.ordering.domain.order;

import java.util.Objects;
import java.util.UUID;

public record OrderId(UUID value) {
    public OrderId {
        Objects.requireNonNull(value, "OrderId");
    }

    public static OrderId newId() {
        return new OrderId(UUID.randomUUID());
    }
}
