package com.bookstore.inventory.domain;

import java.util.UUID;

public record StockLevel(UUID bookId, int onHand, int reserved) {
    public int available() {
        return onHand - reserved;
    }
}
