package com.bookstore.ordering.domain.cart;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CartTest {
    final Instant now = Instant.parse("2026-12-04T03:00:00Z");
    final UUID book = UUID.randomUUID();

    static String code(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void adding_same_book_merges_quantity() {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        cart.addItem(book, 2, now);
        cart.addItem(book, 3, now.plusSeconds(5));
        assertThat(cart.items()).singleElement().satisfies(i -> assertThat(i.quantity()).isEqualTo(5));
        assertThat(cart.updatedAt()).isEqualTo(now.plusSeconds(5));
    }

    @Test
    void max_ten_copies_per_book() {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        cart.addItem(book, 8, now);
        assertThatThrownBy(() -> cart.addItem(book, 3, now))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CART_MAX_QUANTITY"));
        assertThat(cart.quantityOf(book)).isEqualTo(8);
        assertThatThrownBy(() -> cart.changeQuantity(book, 0, now))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CART_QUANTITY_INVALID"));
    }

    @Test
    void remove_and_clear() {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        cart.addItem(book, 1, now);
        assertThatThrownBy(() -> cart.removeItem(UUID.randomUUID(), now))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CART_ITEM_NOT_FOUND"));
        cart.removeItem(book, now);
        assertThat(cart.isEmpty()).isTrue();
        cart.addItem(book, 1, now);
        cart.clear(now);
        assertThat(cart.items()).isEmpty();
    }
}
