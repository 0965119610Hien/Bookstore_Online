package com.bookstore.ordering.domain.order;

import com.bookstore.ordering.domain.cart.Cart;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderFactoryTest {
    final OrderFactory factory = new OrderFactory(new ThresholdShippingFeePolicy(30_000, 300_000));
    final Instant now = Instant.parse("2026-12-04T03:00:00Z");
    final UUID bookA = UUID.randomUUID();
    final UUID bookB = UUID.randomUUID();

    @Test
    void snapshots_title_and_price_and_applies_shipping_fee() {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        cart.addItem(bookA, 2, now);
        cart.addItem(bookB, 1, now);
        var offers = Map.of(
                bookA, new BookOffer(bookA, "Sách A", 100_000, true),
                bookB, new BookOffer(bookB, "Sách B", 50_000, true));

        var order = factory.fromCart(OrderId.newId(), new OrderNumber("DH1"), cart, offers,
                new ShippingAddress("A", "090", "Đà Nẵng"), null, now);

        assertThat(order.lines()).extracting(OrderLine::titleSnapshot, OrderLine::unitPrice, OrderLine::quantity)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Sách A", 100_000L, 2),
                        org.assertj.core.groups.Tuple.tuple("Sách B", 50_000L, 1));
        assertThat(order.subtotal()).isEqualTo(250_000);
        assertThat(order.shippingFee()).isEqualTo(30_000);
        assertThat(order.customerId()).isEqualTo(cart.customerId());
    }

    @Test
    void quote_is_free_from_threshold_and_zero_for_empty_cart() {
        var cart = Cart.createFor(UUID.randomUUID(), now);
        assertThat(factory.quote(cart, Map.of()).total()).isZero();

        cart.addItem(bookA, 3, now);
        var totals = factory.quote(cart, Map.of(bookA, new BookOffer(bookA, "A", 100_000, true)));
        assertThat(totals.subtotal()).isEqualTo(300_000);
        assertThat(totals.shippingFee()).isZero();
        assertThat(totals.freeShippingThreshold()).isEqualTo(300_000);
    }
}
