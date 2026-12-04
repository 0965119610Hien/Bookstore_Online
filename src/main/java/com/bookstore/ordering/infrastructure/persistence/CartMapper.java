package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.cart.CartItem;

/** Cart (domain) ⇄ CartJpaEntity. */
final class CartMapper {
    private CartMapper() {
    }

    static Cart toDomain(CartJpaEntity e) {
        var items = e.items.stream().map(i -> CartItem.restore(i.id, i.bookId, i.quantity)).toList();
        return Cart.restore(e.id, e.userId, items, e.updatedAt, e.version);
    }

    static CartJpaEntity toEntity(Cart cart) {
        var e = new CartJpaEntity(cart.id());
        e.userId = cart.customerId();
        e.updatedAt = cart.updatedAt();
        e.version = cart.version(); // null → persist, có giá trị → merge + kiểm tra optimistic lock
        cart.items().forEach(i -> e.items.add(new CartItemJpaEntity(i.id(), e, i.bookId(), i.quantity())));
        return e;
    }
}
