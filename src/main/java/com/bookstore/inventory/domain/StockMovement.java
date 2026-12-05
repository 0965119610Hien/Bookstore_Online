package com.bookstore.inventory.domain;

import java.time.Instant;
import java.util.UUID;

public record StockMovement(UUID id, UUID bookId, MovementType type, int quantity,
                            String referenceType, String referenceId, String note, UUID createdBy, Instant createdAt) {

    public static StockMovement manual(UUID bookId, MovementType type, int quantity, String note, UUID actor, Instant now) {
        return new StockMovement(UUID.randomUUID(), bookId, type, quantity, "MANUAL", null, note, actor, now);
    }

    public static StockMovement order(UUID bookId, MovementType type, int quantity, UUID orderId, Instant now) {
        return new StockMovement(UUID.randomUUID(), bookId, type, quantity, "ORDER", orderId.toString(), null, null, now);
    }
}
