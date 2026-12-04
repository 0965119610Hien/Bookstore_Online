package com.bookstore.ordering.domain.cart;

import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Giỏ hàng của một khách (aggregate root). Mỗi khách một giỏ, mỗi sách một dòng. */
public class Cart extends AggregateRoot {
    private final UUID id;
    private final UUID customerId;
    private final List<CartItem> items;
    private Instant updatedAt;
    private final Integer version;

    private Cart(UUID id, UUID customerId, List<CartItem> items, Instant updatedAt, Integer version) {
        this.id = id;
        this.customerId = customerId;
        this.items = new ArrayList<>(items);
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Cart createFor(UUID customerId, Instant now) {
        return new Cart(UUID.randomUUID(), customerId, List.of(), now, null);
    }

    /** Chỉ mapper dùng. */
    public static Cart restore(UUID id, UUID customerId, List<CartItem> items, Instant updatedAt, Integer version) {
        return new Cart(id, customerId, items, updatedAt, version);
    }

    /** Thêm sách; nếu đã có thì cộng dồn số lượng (tối đa 10 cuốn/đầu sách). */
    public void addItem(UUID bookId, int quantity, Instant now) {
        CartItem.validQuantity(quantity);
        var existing = find(bookId);
        if (existing.isPresent()) {
            existing.get().changeQuantity(existing.get().quantity() + quantity);
        } else {
            items.add(CartItem.of(bookId, quantity));
        }
        updatedAt = now;
    }

    public void changeQuantity(UUID bookId, int quantity, Instant now) {
        var item = find(bookId).orElseThrow(Cart::itemNotFound);
        item.changeQuantity(quantity);
        updatedAt = now;
    }

    public void removeItem(UUID bookId, Instant now) {
        if (!items.removeIf(i -> i.bookId().equals(bookId))) {
            throw itemNotFound();
        }
        updatedAt = now;
    }

    public void clear(Instant now) {
        items.clear();
        updatedAt = now;
    }

    /** Số cuốn của một sách trong giỏ, 0 nếu chưa có. */
    public int quantityOf(UUID bookId) {
        return find(bookId).map(CartItem::quantity).orElse(0);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    private Optional<CartItem> find(UUID bookId) {
        return items.stream().filter(i -> i.bookId().equals(bookId)).findFirst();
    }

    private static DomainException itemNotFound() {
        return new DomainException("CART_ITEM_NOT_FOUND", "Sách không có trong giỏ hàng");
    }

    public UUID id() { return id; }
    public UUID customerId() { return customerId; }
    public List<CartItem> items() { return List.copyOf(items); }
    public Instant updatedAt() { return updatedAt; }
    /** null: giỏ mới chưa lưu. */
    public Integer version() { return version; }
}
