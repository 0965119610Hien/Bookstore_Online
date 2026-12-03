package com.bookstore.ordering.domain.rule;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.order.BookOffer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PlacementRulesTest {
    final Instant now = Instant.parse("2026-12-04T03:00:00Z");
    final UUID bookA = UUID.randomUUID();
    final UUID bookB = UUID.randomUUID();

    Cart cartWith(int qtyA, int qtyB) {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        if (qtyA > 0) cart.addItem(bookA, qtyA, now);
        if (qtyB > 0) cart.addItem(bookB, qtyB, now);
        return cart;
    }

    Map<UUID, BookOffer> offers(boolean bActive) {
        return Map.of(bookA, new BookOffer(bookA, "Sách A", 100_000, true),
                bookB, new BookOffer(bookB, "Sách B", 50_000, bActive));
    }

    @Test
    void empty_cart_stops_the_chain() {
        var ctx = PlacementRules.evaluate(new PlacementContext(cartWith(0, 0), Map.of(), Map.of(), 999L, 0));
        assertThat(ctx.issues()).extracting(CheckoutIssue::type).containsExactly(IssueType.CART_EMPTY);
    }

    @Test
    void valid_cart_has_no_issue() {
        var ctx = PlacementRules.evaluate(new PlacementContext(cartWith(2, 1), offers(true),
                Map.of(bookA, 5, bookB, 5), 280_000L, 280_000));
        assertThat(ctx.hasIssues()).isFalse();
    }

    @Test
    void reports_each_problem_book_by_name() {
        var ctx = PlacementRules.evaluate(new PlacementContext(cartWith(3, 1), offers(false),
                Map.of(bookA, 2), null, 0));
        assertThat(ctx.issues()).extracting(CheckoutIssue::title, CheckoutIssue::type).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("Sách B", IssueType.BOOK_UNAVAILABLE),
                org.assertj.core.groups.Tuple.tuple("Sách A", IssueType.OUT_OF_STOCK));
        assertThat(ctx.issues()).filteredOn(i -> i.type() == IssueType.OUT_OF_STOCK)
                .singleElement().satisfies(i -> assertThat(i.available()).isEqualTo(2));
    }

    @Test
    void price_change_is_reported_alone() {
        var ctx = PlacementRules.evaluate(new PlacementContext(cartWith(1, 0), offers(true),
                Map.of(bookA, 5), 90_000L, 130_000));
        assertThat(ctx.onlyPriceChanged()).isTrue();
    }
}
