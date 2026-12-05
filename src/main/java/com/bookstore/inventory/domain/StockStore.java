package com.bookstore.inventory.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface StockStore {
    record Line(UUID bookId, int quantity) {}
    enum HeldAction { RELEASED, COMMITTED }

    StockLevel level(UUID bookId);
    Map<UUID, Integer> available(Collection<UUID> bookIds);
    Map<UUID, Integer> inStock();
    void initialize(UUID bookId, Instant now);
    boolean apply(UUID bookId, int onHandDelta, int reservedDelta, Instant now);
    void saveHold(UUID orderId, Line line, Instant now);
    List<Line> transitionHeld(UUID orderId, HeldAction action);
    List<Line> markRestocked(UUID orderId, Instant now);
    void append(StockMovement movement);
}
