package com.bookstore.ordering.domain.cart;

import com.bookstore.ordering.domain.Limits;
import com.bookstore.shared.domain.DomainException;

import java.util.UUID;

/** Một sách trong giỏ. Không lưu giá: giỏ luôn hiển thị giá hiện tại của catalog. */
public final class CartItem {
    private final UUID id;
    private final UUID bookId;
    private int quantity;

    private CartItem(UUID id, UUID bookId, int quantity) {
        this.id = id;
        this.bookId = bookId;
        this.quantity = validQuantity(quantity);
    }

    static CartItem of(UUID bookId, int quantity) {
        return new CartItem(UUID.randomUUID(), bookId, quantity);
    }

    /** Chỉ mapper dùng. */
    public static CartItem restore(UUID id, UUID bookId, int quantity) {
        return new CartItem(id, bookId, quantity);
    }

    void changeQuantity(int quantity) {
        this.quantity = validQuantity(quantity);
    }

    static int validQuantity(int quantity) {
        if (quantity < 1) {
            throw new DomainException("CART_QUANTITY_INVALID", "Số lượng phải từ 1 trở lên");
        }
        if (quantity > Limits.MAX_QUANTITY_PER_BOOK) {
            throw new DomainException("CART_MAX_QUANTITY",
                    "Mỗi đầu sách chỉ mua tối đa " + Limits.MAX_QUANTITY_PER_BOOK + " cuốn");
        }
        return quantity;
    }

    public UUID id() { return id; }
    public UUID bookId() { return bookId; }
    public int quantity() { return quantity; }
}
