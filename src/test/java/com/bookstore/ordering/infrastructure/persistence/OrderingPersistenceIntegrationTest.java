package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.order.Actor;
import com.bookstore.ordering.domain.order.ActorRole;
import com.bookstore.ordering.domain.order.Order;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderLine;
import com.bookstore.ordering.domain.order.OrderStatus;
import com.bookstore.ordering.domain.order.ShippingAddress;
import com.bookstore.support.PostgresTestcontainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Chạy Flyway thật (V3) và ddl-auto=validate trên PostgreSQL 16, nên cũng kiểm tra entity khớp migration. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainer.class, JpaOrderRepository.class, JpaCartRepository.class, JpaOrderNumberGenerator.class,
        JpaOrderQueries.class, PurchaseVerifierAdapter.class, OrderStatsAdapter.class})
class OrderingPersistenceIntegrationTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    @Autowired JpaOrderRepository orders;
    @Autowired JpaCartRepository carts;
    @Autowired JpaOrderNumberGenerator numbers;
    @Autowired JpaOrderQueries queries;
    @Autowired PurchaseVerifierAdapter purchases;
    @Autowired OrderStatsAdapter stats;
    @Autowired TestEntityManager em;
    @Autowired JdbcTemplate jdbc;
    Actor staff;

    /** Tài khoản thật trong identity.accounts, vì ordering có FK tới đó (khách, NVBH, shipper). */
    UUID account(String role) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into identity.accounts (id, email, password_hash, role, status, created_at, updated_at)
                values (?, ?, 'x', ?, 'ACTIVE', now(), now())""", id, id + "@example.com", role);
        return id;
    }

    /** Sách thật trong catalog.books, vì dòng giỏ và dòng đơn có FK tới đó. */
    UUID book() {
        var id = UUID.randomUUID();
        var code = id.toString().substring(0, 13);
        jdbc.update("""
                insert into catalog.books (id, isbn, title, slug, price, created_at, updated_at)
                values (?, ?, 'Sách kiểm thử', ?, 85000, now(), now())""", id, code, "sach-" + code);
        return id;
    }

    @BeforeEach
    void setUp() {
        staff = new Actor(account("SALES_STAFF"), ActorRole.SALES_STAFF);
    }

    Order newOrder(UUID customer, UUID book, int qty) {
        var lines = List.of(OrderLine.of(book, "Dế Mèn phiêu lưu ký", 85_000, qty),
                OrderLine.of(book(), "Tắt đèn", 60_000, 1));
        return Order.place(OrderId.newId(), numbers.next(T0), customer, lines,
                new ShippingAddress("Nguyễn Văn A", "0905123456", "12 Lê Duẩn, Đà Nẵng"), 30_000, "ghi chú", T0);
    }

    Order reload(Order order) {
        em.clear();
        return orders.findById(order.id()).orElseThrow();
    }

    @Test
    void order_round_trip_with_lines_history_and_version() {
        var order = newOrder(account("CUSTOMER"), book(), 2);
        orders.save(order);

        var loaded = reload(order);
        assertThat(loaded.orderNo().value()).matches("DH261204\\d{6}");
        assertThat(loaded.total()).isEqualTo(260_000);
        assertThat(loaded.lines()).hasSize(2);
        assertThat(loaded.history()).singleElement().satisfies(h -> assertThat(h.to()).isEqualTo(OrderStatus.PENDING));
        assertThat(loaded.version()).isZero();

        var shipper = account("SHIPPER");
        loaded.confirm(staff, shipper, T0.plusSeconds(60));
        orders.save(loaded);

        var confirmed = reload(order);
        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(confirmed.shipperId()).isEqualTo(shipper);
        assertThat(confirmed.history()).extracting(h -> h.to()).containsExactly(OrderStatus.PENDING, OrderStatus.CONFIRMED);
        assertThat(confirmed.version()).isEqualTo(1);
    }

    @Test
    void stale_version_is_rejected() {
        var order = newOrder(account("CUSTOMER"), book(), 1);
        orders.save(order);
        var first = reload(order);
        em.clear();
        var second = orders.findById(order.id()).orElseThrow();

        first.reject(staff, "Hết hàng", T0);
        orders.save(first);
        em.clear();

        second.confirm(staff, account("SHIPPER"), T0);
        assertThatThrownBy(() -> orders.save(second)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void cart_items_are_added_changed_and_removed() {
        var customer = account("CUSTOMER");
        var bookA = book();
        var bookB = book();
        var cart = Cart.createFor(customer, T0);
        cart.addItem(bookA, 1, T0);
        cart.addItem(bookB, 2, T0);
        carts.save(cart);
        em.flush();
        em.clear();

        var loaded = carts.findByCustomerId(customer).orElseThrow();
        assertThat(loaded.items()).hasSize(2);
        loaded.changeQuantity(bookA, 4, T0);
        loaded.removeItem(bookB, T0);
        carts.save(loaded);
        em.flush();
        em.clear();

        var after = carts.findByCustomerId(customer).orElseThrow();
        assertThat(after.items()).singleElement().satisfies(i -> {
            assertThat(i.bookId()).isEqualTo(bookA);
            assertThat(i.quantity()).isEqualTo(4);
        });
    }

    @Test
    void stale_cart_is_rejected_instead_of_overwriting() {
        var customer = account("CUSTOMER");
        var cart = Cart.createFor(customer, T0);
        cart.addItem(book(), 1, T0);
        carts.save(cart);
        em.flush();
        em.clear();

        var tabA = carts.findByCustomerId(customer).orElseThrow();
        em.clear();
        var tabB = carts.findByCustomerId(customer).orElseThrow();
        tabA.addItem(book(), 2, T0.plusSeconds(1)); // updated_at đổi → version tăng
        carts.save(tabA);
        em.flush();
        em.clear();

        tabB.clear(T0.plusSeconds(2));
        assertThatThrownBy(() -> {
            carts.save(tabB);
            em.flush();
        }).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void queries_purchase_verifier_and_stats() {
        var customer = account("CUSTOMER");
        var book = book();
        var shipper = account("SHIPPER");
        var delivered = newOrder(customer, book, 3);
        delivered.confirm(staff, shipper, T0);
        delivered.markShipping(shipper, T0);
        delivered.markDelivered(shipper, T0.plusSeconds(3600));
        orders.save(delivered);
        var pending = newOrder(customer, book, 1);
        orders.save(pending);
        em.clear();

        var page = queries.findByCustomer(customer, PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "placedAt")));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(s -> s.status()).containsExactlyInAnyOrder("DELIVERED", "PENDING");
        assertThat(page.getContent()).filteredOn(s -> s.status().equals("DELIVERED"))
                .singleElement().satisfies(s -> assertThat(s.totalQuantity()).isEqualTo(4));

        var byStatus = queries.search("PENDING", null, PageRequest.of(0, 10));
        assertThat(byStatus.getContent()).extracting(s -> s.id()).contains(pending.id().value());
        var byKeyword = queries.search(null, pending.orderNo().value().substring(2).toLowerCase(), PageRequest.of(0, 10));
        assertThat(byKeyword.getContent()).extracting(s -> s.orderNo()).containsExactly(pending.orderNo().value());
        assertThat(queries.search(null, "0905123", PageRequest.of(0, 50)).getTotalElements()).isGreaterThanOrEqualTo(2);

        var detail = queries.findDetail(delivered.id().value()).orElseThrow();
        assertThat(detail.lines()).hasSize(2);
        assertThat(detail.history()).extracting(h -> h.toStatus())
                .containsExactly("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED");

        var deliveredLine = delivered.lines().get(0).id();
        assertThat(purchases.findDeliveredLine(customer, deliveredLine)).hasValueSatisfying(p -> assertThat(p.bookId()).isEqualTo(book));
        assertThat(purchases.hasDelivered(UUID.randomUUID(), deliveredLine)).isFalse();
        assertThat(purchases.hasDelivered(customer, pending.lines().get(0).id())).isFalse();

        assertThat(stats.countByStatus()).containsKeys("PENDING", "FAILED").hasSize(8);
        var revenue = stats.revenue(T0, T0.plusSeconds(7200));
        assertThat(revenue.orderCount()).isGreaterThanOrEqualTo(1);
        assertThat(stats.bestSellers(T0, T0.plusSeconds(7200), 5)).extracting(b -> b.bookId()).contains(book);
    }
}
