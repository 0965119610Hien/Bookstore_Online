package com.bookstore.inventory;

import com.bookstore.shared.domain.DomainException;

import java.util.UUID;

/** Ném bởi {@link StockReservationPort#reserve} khi một sách không đủ tồn. */
public class OutOfStockException extends DomainException {
    private final UUID bookId;
    private final int requested;
    private final int available;

    public OutOfStockException(UUID bookId, int requested, int available) {
        super("OUT_OF_STOCK", "Sách không đủ số lượng trong kho (cần " + requested + ", còn " + available + ")");
        this.bookId = bookId;
        this.requested = requested;
        this.available = available;
    }

    public UUID bookId() { return bookId; }
    public int requested() { return requested; }
    public int available() { return available; }
}
