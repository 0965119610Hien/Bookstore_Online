package com.bookstore.inventory.application;

import com.bookstore.inventory.domain.StockLevel;
import java.util.UUID;

public record StockView(UUID bookId, int onHand, int reserved, int available) {
    static StockView from(StockLevel level) {
        return new StockView(level.bookId(), level.onHand(), level.reserved(), level.available());
    }
}
