package com.bookstore.ordering.domain.order;

import com.bookstore.shared.domain.DomainException;

import java.util.UUID;

/** Một dòng đơn (entity trong aggregate Order). Tên và giá được chốt lúc đặt, không đổi về sau. */
public final class OrderLine {
    private final UUID id;
    private final UUID bookId;
    private final String titleSnapshot;
    private final long unitPrice;
    private final int quantity;

    private OrderLine(UUID id, UUID bookId, String titleSnapshot, long unitPrice, int quantity) {
        if (quantity <= 0) throw new DomainException("ORDER_LINE_QUANTITY_INVALID", "Số lượng phải lớn hơn 0");
        if (unitPrice < 0) throw new DomainException("ORDER_LINE_PRICE_INVALID", "Đơn giá không hợp lệ");
        this.id = id;
        this.bookId = bookId;
        this.titleSnapshot = titleSnapshot;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    public static OrderLine of(UUID bookId, String titleSnapshot, long unitPrice, int quantity) {
        return new OrderLine(UUID.randomUUID(), bookId, titleSnapshot, unitPrice, quantity);
    }

    /** Chỉ mapper dùng. */
    public static OrderLine restore(UUID id, UUID bookId, String titleSnapshot, long unitPrice, int quantity) {
        return new OrderLine(id, bookId, titleSnapshot, unitPrice, quantity);
    }

    public long lineTotal() {
        return unitPrice * quantity;
    }

    public UUID id() { return id; }
    public UUID bookId() { return bookId; }
    public String titleSnapshot() { return titleSnapshot; }
    public long unitPrice() { return unitPrice; }
    public int quantity() { return quantity; }
}
