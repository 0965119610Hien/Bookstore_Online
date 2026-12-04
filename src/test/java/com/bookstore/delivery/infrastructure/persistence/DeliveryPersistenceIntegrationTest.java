package com.bookstore.delivery.infrastructure.persistence;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;
import com.bookstore.delivery.domain.DeliveryStatus;
import com.bookstore.support.PostgresTestcontainer;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Chạy Flyway thật (V6) và ddl-auto=validate trên PostgreSQL 16, nên cũng kiểm tra entity khớp migration. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainer.class, JpaDeliveryRepository.class, JpaDeliveryQueries.class})
class DeliveryPersistenceIntegrationTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    @Autowired JpaDeliveryRepository deliveries;
    @Autowired JpaDeliveryQueries queries;
    @Autowired TestEntityManager em;
    @Autowired JdbcTemplate jdbc;

    UUID shipper;
    UUID customer;

    /** Tài khoản thật trong identity.accounts (FK shipper_id). */
    UUID account(String role) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into identity.accounts (id, email, password_hash, role, status, created_at, updated_at)
                values (?, ?, 'x', ?, 'ACTIVE', now(), now())""", id, id + "@example.com", role);
        return id;
    }

    /** Đơn CONFIRMED thật trong ordering.orders (FK order_id). */
    UUID confirmedOrder(String orderNo, UUID shipperId) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into ordering.orders (id, order_no, customer_id, status, receiver_name, receiver_phone,
                    shipping_address, subtotal, shipping_fee, total, shipper_id, placed_at, confirmed_at)
                values (?, ?, ?, 'CONFIRMED', 'Nguyễn Văn A', '0905123456', '12 Lê Duẩn, Đà Nẵng',
                    230000, 30000, 260000, ?, now(), now())""", id, orderNo, customer, shipperId);
        return id;
    }

    Delivery newDelivery(String orderNo, UUID shipperId, Instant assignedAt) {
        var orderId = confirmedOrder(orderNo, shipperId);
        return Delivery.assign(DeliveryId.newId(), orderId, orderNo, shipperId, "Nguyễn Văn A", "0905123456",
                "12 Lê Duẩn, Đà Nẵng", 260_000, assignedAt);
    }

    Delivery reload(Delivery d) {
        em.flush();
        em.clear();
        return deliveries.findById(d.id()).orElseThrow();
    }

    static String orderNo() {
        return "DH" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    @BeforeEach
    void setUp() {
        shipper = account("SHIPPER");
        customer = account("CUSTOMER");
    }

    @Test
    void round_trip_through_lifecycle_with_version() {
        var d = newDelivery(orderNo(), shipper, T0);
        deliveries.save(d);

        var loaded = reload(d);
        assertThat(loaded.status()).isEqualTo(DeliveryStatus.AWAITING_PICKUP);
        assertThat(loaded.orderId()).isEqualTo(d.orderId());
        assertThat(loaded.orderNo()).isEqualTo(d.orderNo());
        assertThat(loaded.shipperId()).isEqualTo(shipper);
        assertThat(loaded.receiverName()).isEqualTo("Nguyễn Văn A");
        assertThat(loaded.address()).isEqualTo("12 Lê Duẩn, Đà Nẵng");
        assertThat(loaded.codAmount()).isEqualTo(260_000);
        assertThat(loaded.assignedAt()).isEqualTo(T0);
        assertThat(loaded.version()).isZero();

        loaded.pickUp(shipper, T0.plusSeconds(60));
        deliveries.save(loaded);
        var inTransit = reload(d);
        assertThat(inTransit.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
        assertThat(inTransit.pickedUpAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(inTransit.version()).isEqualTo(1);

        inTransit.returnByCustomer(shipper, "Sách bị rách bìa", T0.plusSeconds(120));
        deliveries.save(inTransit);
        var returned = reload(d);
        assertThat(returned.status()).isEqualTo(DeliveryStatus.RETURNED);
        assertThat(returned.reason()).isEqualTo("Sách bị rách bìa");
        assertThat(returned.closedAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(returned.version()).isEqualTo(2);

        assertThat(deliveries.findByOrderId(d.orderId())).hasValueSatisfying(x -> assertThat(x.id()).isEqualTo(d.id()));
        assertThat(deliveries.findByOrderId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void one_delivery_per_order() {
        var first = newDelivery(orderNo(), shipper, T0);
        deliveries.save(first);
        em.flush();

        var duplicate = Delivery.assign(DeliveryId.newId(), first.orderId(), first.orderNo(), shipper, "B", "09",
                "HN", 1, T0);
        assertThatThrownBy(() -> {
            deliveries.save(duplicate);
            em.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class, ConstraintViolationException.class)
                .hasMessageContaining("uq_deliveries_order");
    }

    @Test
    void stale_version_is_rejected() {
        var d = newDelivery(orderNo(), shipper, T0);
        deliveries.save(d);
        var tabA = reload(d);
        em.clear();
        var tabB = deliveries.findById(d.id()).orElseThrow();

        tabA.pickUp(shipper, T0.plusSeconds(60));
        deliveries.save(tabA);
        em.flush();
        em.clear();

        tabB.cancel("Hủy", T0.plusSeconds(61));
        assertThatThrownBy(() -> {
            deliveries.save(tabB);
            em.flush();
        }).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void shipper_list_only_shows_own_deliveries_filtered_and_newest_first() {
        var other = account("SHIPPER");
        var older = newDelivery(orderNo(), shipper, T0);
        var newer = newDelivery(orderNo(), shipper, T0.plusSeconds(3600));
        var othersDelivery = newDelivery(orderNo(), other, T0.plusSeconds(7200));
        deliveries.save(older);
        deliveries.save(newer);
        deliveries.save(othersDelivery);
        em.flush();
        var picked = deliveries.findById(newer.id()).orElseThrow();
        picked.pickUp(shipper, T0.plusSeconds(4000));
        deliveries.save(picked);
        em.flush();
        em.clear();

        var newestFirst = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "assignedAt"));
        var all = queries.findForShipper(shipper, null, newestFirst);
        assertThat(all.getTotalElements()).isEqualTo(2);
        assertThat(all.getContent()).extracting(v -> v.id()).containsExactly(newer.id().value(), older.id().value());
        assertThat(all.getContent().get(0)).satisfies(v -> {
            assertThat(v.status()).isEqualTo("IN_TRANSIT");
            assertThat(v.orderNo()).isEqualTo(newer.orderNo());
            assertThat(v.codAmount()).isEqualTo(260_000);
            assertThat(v.pickedUpAt()).isEqualTo(T0.plusSeconds(4000));
        });

        var awaiting = queries.findForShipper(shipper, "AWAITING_PICKUP", newestFirst);
        assertThat(awaiting.getContent()).extracting(v -> v.id()).containsExactly(older.id().value());

        var paged = queries.findForShipper(shipper, null, PageRequest.of(1, 1, Sort.by(Sort.Direction.DESC, "assignedAt")));
        assertThat(paged.getTotalElements()).isEqualTo(2);
        assertThat(paged.getTotalPages()).isEqualTo(2);
        assertThat(paged.getContent()).extracting(v -> v.id()).containsExactly(older.id().value());

        assertThat(queries.findForShipper(other, null, newestFirst).getContent())
                .extracting(v -> v.id()).containsExactly(othersDelivery.id().value());
    }

    @Test
    void detail_is_only_visible_to_assigned_shipper() {
        var d = newDelivery(orderNo(), shipper, T0);
        deliveries.save(d);
        em.flush();
        em.clear();

        assertThat(queries.findDetailForShipper(d.id().value(), shipper)).hasValueSatisfying(v -> {
            assertThat(v.orderNo()).isEqualTo(d.orderNo());
            assertThat(v.status()).isEqualTo("AWAITING_PICKUP");
            assertThat(v.receiverPhone()).isEqualTo("0905123456");
            assertThat(v.reason()).isNull();
            assertThat(v.actions()).isEmpty();
        });
        assertThat(queries.findDetailForShipper(d.id().value(), account("SHIPPER"))).isEmpty();
        assertThat(queries.findDetailForShipper(UUID.randomUUID(), shipper)).isEmpty();
    }
}
