package com.bookstore.ordering.application;

import com.bookstore.ordering.domain.order.OrderFactory;
import com.bookstore.ordering.domain.order.OrderStatus;
import com.bookstore.ordering.domain.order.ThresholdShippingFeePolicy;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckoutFacadeTest {
    final Clock clock = Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneOffset.UTC);
    final InMemoryDoubles.Carts carts = new InMemoryDoubles.Carts();
    final InMemoryDoubles.Orders orders = new InMemoryDoubles.Orders();
    final InMemoryDoubles.Books books = new InMemoryDoubles.Books();
    final InMemoryDoubles.Stock stock = new InMemoryDoubles.Stock();
    final InMemoryDoubles.Addresses addresses = new InMemoryDoubles.Addresses();
    final List<Object> events = new ArrayList<>();
    final UUID customer = UUID.randomUUID();

    CartService cartService;
    CheckoutFacade checkout;
    UUID bookA;
    UUID bookB;

    @BeforeEach
    void setUp() {
        var factory = new OrderFactory(new ThresholdShippingFeePolicy(30_000, 300_000));
        var catalog = new CatalogTranslator(books);
        cartService = new CartService(carts, catalog, stock, factory, clock);
        checkout = new CheckoutFacade(carts, orders, new InMemoryDoubles.Numbers(), factory, catalog, stock,
                addresses, cartService, events::add, clock);
        bookA = books.add("Sách A", 100_000, true);
        bookB = books.add("Sách B", 50_000, true);
        stock.available.put(bookA, 5);
        stock.available.put(bookB, 5);
    }

    String code(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void places_order_reserves_stock_and_empties_cart() {
        cartService.addItem(customer, bookA, 2);
        cartService.addItem(customer, bookB, 1);
        var preview = checkout.preview(customer);
        assertThat(preview.cart().total()).isEqualTo(280_000); // 250k + 30k phí
        assertThat(preview.cart().issues()).isEmpty();

        var placed = checkout.placeOrder(new PlaceOrderCommand(customer, addresses.addressId, "Gọi trước", 280_000));

        var order = orders.byId.values().iterator().next();
        assertThat(placed.total()).isEqualTo(280_000);
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.shippingAddress().fullAddress()).isEqualTo("12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng");
        assertThat(stock.reserved).containsKey(order.id().value());
        assertThat(carts.byCustomer.get(customer).isEmpty()).isTrue();
    }

    @Test
    void free_shipping_from_300k() {
        cartService.addItem(customer, bookA, 3);
        assertThat(cartService.getCart(customer).shippingFee()).isZero();
    }

    @Test
    void cannot_add_more_than_stock_or_ten_copies() {
        assertThatThrownBy(() -> cartService.addItem(customer, bookA, 6))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CART_OUT_OF_STOCK"));
        stock.available.put(bookA, 50);
        cartService.addItem(customer, bookA, 9);
        assertThatThrownBy(() -> cartService.addItem(customer, bookA, 2))
                .satisfies(e -> assertThat(code(e)).isEqualTo("CART_MAX_QUANTITY"));
    }

    @Test
    void price_change_returns_new_total_and_creates_nothing() {
        cartService.addItem(customer, bookA, 1);
        books.changePrice(bookA, 110_000);

        assertThatThrownBy(() -> checkout.placeOrder(new PlaceOrderCommand(customer, addresses.addressId, null, 130_000)))
                .isInstanceOfSatisfying(OrderPriceChangedException.class, e -> assertThat(e.newTotal()).isEqualTo(140_000));
        assertThat(orders.byId).isEmpty();
    }

    @Test
    void hidden_book_blocks_order_and_names_it() {
        cartService.addItem(customer, bookA, 1);
        var hidden = books.add("Sách bị ẩn", 10_000, true);
        stock.available.put(hidden, 5);
        cartService.addItem(customer, hidden, 1);
        books.books.put(hidden, new com.bookstore.catalog.BookSnapshot(hidden, "Sách bị ẩn", "x", null, 10_000, false));

        assertThat(cartService.getCart(customer).issues()).extracting(CheckoutIssueView::type).containsExactly("BOOK_UNAVAILABLE");
        assertThatThrownBy(() -> checkout.placeOrder(new PlaceOrderCommand(customer, addresses.addressId, null, 0)))
                .isInstanceOfSatisfying(CheckoutRejectedException.class, e ->
                        assertThat(e.issues()).extracting(CheckoutIssueView::title).containsExactly("Sách bị ẩn"));
    }

    @Test
    void lost_race_on_last_copy_is_reported_as_out_of_stock() {
        cartService.addItem(customer, bookA, 1);
        stock.failOnReserve = bookA;
        assertThatThrownBy(() -> checkout.placeOrder(new PlaceOrderCommand(customer, addresses.addressId, null, 130_000)))
                .isInstanceOfSatisfying(CheckoutRejectedException.class, e ->
                        assertThat(e.issues()).singleElement().satisfies(i -> {
                            assertThat(i.type()).isEqualTo("OUT_OF_STOCK");
                            assertThat(i.title()).isEqualTo("Sách A");
                        }));
        assertThat(carts.byCustomer.get(customer).isEmpty()).isFalse(); // giỏ giữ nguyên
    }

    @Test
    void empty_cart_and_foreign_address_are_rejected() {
        assertThatThrownBy(() -> checkout.placeOrder(new PlaceOrderCommand(customer, addresses.addressId, null, 0)))
                .isInstanceOf(CheckoutRejectedException.class);
        cartService.addItem(customer, bookA, 1);
        assertThatThrownBy(() -> checkout.placeOrder(new PlaceOrderCommand(customer, UUID.randomUUID(), null, 130_000)))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_ADDRESS_NOT_FOUND"));
    }
}
