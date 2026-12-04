package com.bookstore.payment.infrastructure.persistence;

import com.bookstore.payment.CashTotal;
import com.bookstore.payment.ShipperCash;
import com.bookstore.payment.application.query.ShipperCashView;
import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;
import com.bookstore.payment.domain.CashStatus;
import com.bookstore.payment.domain.PaymentMethodType;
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

/** Chạy Flyway thật (V7) và ddl-auto=validate trên PostgreSQL 16, nên cũng kiểm tra entity khớp migration. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainer.class, JpaCashPaymentRepository.class, JpaPaymentQueries.class, CashStatsAdapter.class})
class PaymentPersistenceIntegrationTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    @Autowired JpaCashPaymentRepository payments;
    @Autowired JpaPaymentQueries queries;
    @Autowired CashStatsAdapter stats;
    @Autowired TestEntityManager em;
    @Autowired JdbcTemplate jdbc;

    UUID customer;
    UUID shipperA;
    UUID shipperB;
    UUID staff;

    UUID account(String role) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into identity.accounts (id, email, password_hash, role, status, created_at, updated_at)
                values (?, ?, 'x', ?, 'ACTIVE', now(), now())""", id, id + "@example.com", role);
        return id;
    }

    /** Đơn thật trong ordering.orders (FK order_id). */
    UUID order(String orderNo) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into ordering.orders (id, order_no, customer_id, status, receiver_name, receiver_phone,
                    shipping_address, subtotal, shipping_fee, total, shipper_id, placed_at, confirmed_at)
                values (?, ?, ?, 'CONFIRMED', 'Nguyễn Văn A', '0905123456', '12 Lê Duẩn, Đà Nẵng',
                    230000, 30000, 260000, ?, now(), now())""", id, orderNo, customer, shipperA);
        return id;
    }

    static String orderNo() {
        return "DH" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    CashPayment open(String orderNo, long amount, Instant createdAt) {
        return CashPayment.open(CashPaymentId.newId(), order(orderNo), orderNo, amount, PaymentMethodType.CASH,
                createdAt);
    }

    /** Lưu khoản thu đã đi tới trạng thái mong muốn (mỗi bước lưu một lần, đúng như ứng dụng). */
    CashPayment stored(long amount, Instant createdAt, CashStatus target, UUID shipper, Instant remittedAt) {
        var p = open(orderNo(), amount, createdAt);
        payments.save(p);
        if (target == CashStatus.PENDING) {
            return reload(p);
        }
        var loaded = reload(p);
        if (target == CashStatus.VOIDED) {
            loaded.voidPayment(createdAt.plusSeconds(60));
            payments.save(loaded);
            return reload(p);
        }
        loaded.collect(shipper, amount, createdAt.plusSeconds(60));
        payments.save(loaded);
        if (target == CashStatus.REMITTED) {
            var collected = reload(p);
            collected.remit(staff, remittedAt);
            payments.save(collected);
        }
        return reload(p);
    }

    CashPayment reload(CashPayment p) {
        em.flush();
        em.clear();
        return payments.findById(p.id()).orElseThrow();
    }

    @BeforeEach
    void setUp() {
        jdbc.update("delete from payment.cash_payments");
        customer = account("CUSTOMER");
        shipperA = account("SHIPPER");
        shipperB = account("SHIPPER");
        staff = account("SALES_STAFF");
    }

    // ---------------------------------------------------------------- repository

    @Test
    void round_trip_through_lifecycle_with_version() {
        var p = open(orderNo(), 260_000, T0);
        payments.save(p);

        var loaded = reload(p);
        assertThat(loaded.status()).isEqualTo(CashStatus.PENDING);
        assertThat(loaded.orderId()).isEqualTo(p.orderId());
        assertThat(loaded.orderNo()).isEqualTo(p.orderNo());
        assertThat(loaded.amount()).isEqualTo(260_000);
        assertThat(loaded.method()).isEqualTo(PaymentMethodType.CASH);
        assertThat(loaded.createdAt()).isEqualTo(T0);
        assertThat(loaded.version()).isZero();

        loaded.collect(shipperA, 260_000, T0.plusSeconds(60));
        payments.save(loaded);
        var collected = reload(p);
        assertThat(collected.status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(collected.collectedBy()).isEqualTo(shipperA);
        assertThat(collected.collectedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(collected.version()).isEqualTo(1);

        collected.remit(staff, T0.plusSeconds(120));
        payments.save(collected);
        var remitted = reload(p);
        assertThat(remitted.status()).isEqualTo(CashStatus.REMITTED);
        assertThat(remitted.remittedTo()).isEqualTo(staff);
        assertThat(remitted.remittedAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(remitted.version()).isEqualTo(2);

        assertThat(payments.findByOrderId(p.orderId())).hasValueSatisfying(x -> assertThat(x.id()).isEqualTo(p.id()));
        assertThat(payments.findByOrderId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void one_payment_per_order() {
        var first = open(orderNo(), 260_000, T0);
        payments.save(first);
        em.flush();

        var duplicate = CashPayment.open(CashPaymentId.newId(), first.orderId(), first.orderNo(), 1,
                PaymentMethodType.CASH, T0);
        assertThatThrownBy(() -> {
            payments.save(duplicate);
            em.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class, ConstraintViolationException.class)
                .hasMessageContaining("uq_cash_payments_order");
    }

    /** Hai NVBH cùng xác nhận một khoản: bản lưu sau bị từ chối. */
    @Test
    void stale_version_is_rejected() {
        var p = stored(260_000, T0, CashStatus.COLLECTED, shipperA, null);
        em.clear();
        var tabA = payments.findById(p.id()).orElseThrow();
        var tabB = payments.findById(p.id()).orElseThrow();

        tabA.remit(staff, T0.plusSeconds(600));
        payments.save(tabA);
        em.flush();
        em.clear();

        tabB.remit(account("ADMIN"), T0.plusSeconds(601));
        assertThatThrownBy(() -> {
            payments.save(tabB);
            em.flush();
        }).isInstanceOf(OptimisticLockingFailureException.class);
    }

    // ---------------------------------------------------------------- query cho NVBH

    @Test
    void staff_list_filters_by_status_shipper_and_order_no_newest_first() {
        var pending = stored(100_000, T0, CashStatus.PENDING, null, null);
        var aOld = stored(200_000, T0.plusSeconds(10), CashStatus.COLLECTED, shipperA, null);
        var aNew = stored(300_000, T0.plusSeconds(20), CashStatus.COLLECTED, shipperA, null);
        var b = stored(400_000, T0.plusSeconds(30), CashStatus.COLLECTED, shipperB, null);
        var remitted = stored(500_000, T0.plusSeconds(40), CashStatus.REMITTED, shipperA, T0.plusSeconds(500));
        var newest = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

        var all = queries.findForStaff(null, null, null, newest);
        assertThat(all.getTotalElements()).isEqualTo(5);
        assertThat(all.getContent()).extracting(v -> v.id())
                .containsExactly(remitted.id().value(), b.id().value(), aNew.id().value(), aOld.id().value(),
                        pending.id().value());

        var collectedByA = queries.findForStaff("COLLECTED", shipperA, null, newest);
        assertThat(collectedByA.getContent()).extracting(v -> v.id())
                .containsExactly(aNew.id().value(), aOld.id().value());
        assertThat(collectedByA.getContent().get(0)).satisfies(v -> {
            assertThat(v.status()).isEqualTo("COLLECTED");
            assertThat(v.method()).isEqualTo("CASH");
            assertThat(v.amount()).isEqualTo(300_000);
            assertThat(v.collectedBy()).isEqualTo(shipperA);
            assertThat(v.collectedAt()).isEqualTo(T0.plusSeconds(80));
            assertThat(v.remittedTo()).isNull();
        });

        var byOrderNo = queries.findForStaff(null, null, b.orderNo().substring(3, 9), newest);
        assertThat(byOrderNo.getContent()).extracting(v -> v.id()).containsExactly(b.id().value());

        var page2 = queries.findForStaff(null, null, null, PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt")));
        assertThat(page2.getTotalElements()).isEqualTo(5);
        assertThat(page2.getTotalPages()).isEqualTo(3);
        assertThat(page2.getContent()).extracting(v -> v.id()).containsExactly(aNew.id().value(), aOld.id().value());

        var byAmount = queries.findForStaff(null, null, null, PageRequest.of(0, 20, Sort.by("amount")));
        assertThat(byAmount.getContent()).extracting(v -> v.amount())
                .containsExactly(100_000L, 200_000L, 300_000L, 400_000L, 500_000L);
    }

    @Test
    void like_wildcards_in_order_no_filter_are_literal() {
        stored(100_000, T0, CashStatus.PENDING, null, null);
        var newest = PageRequest.of(0, 20);
        assertThat(queries.findForStaff(null, null, "%", newest).getTotalElements()).isZero();
        assertThat(queries.findForStaff(null, null, "_", newest).getTotalElements()).isZero();
        assertThat(queries.findForStaff(null, null, "DH", newest).getTotalElements()).isEqualTo(1);
    }

    @Test
    void find_by_id_returns_view() {
        var p = stored(260_000, T0, CashStatus.REMITTED, shipperA, T0.plusSeconds(900));
        assertThat(queries.findById(p.id().value())).hasValueSatisfying(v -> {
            assertThat(v.orderId()).isEqualTo(p.orderId());
            assertThat(v.orderNo()).isEqualTo(p.orderNo());
            assertThat(v.status()).isEqualTo("REMITTED");
            assertThat(v.remittedTo()).isEqualTo(staff);
            assertThat(v.remittedAt()).isEqualTo(T0.plusSeconds(900));
            assertThat(v.createdAt()).isEqualTo(T0);
        });
        assertThat(queries.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void outstanding_groups_collected_money_by_shipper_most_first() {
        stored(100_000, T0, CashStatus.COLLECTED, shipperA, null);
        stored(150_000, T0, CashStatus.COLLECTED, shipperA, null);
        stored(400_000, T0, CashStatus.COLLECTED, shipperB, null);
        stored(999_000, T0, CashStatus.REMITTED, shipperA, T0.plusSeconds(500));
        stored(888_000, T0, CashStatus.PENDING, null, null);
        stored(777_000, T0, CashStatus.VOIDED, null, null);

        assertThat(queries.outstandingByShipper()).containsExactly(
                new ShipperCashView(shipperB, 1, 400_000),
                new ShipperCashView(shipperA, 2, 250_000));
    }

    // ---------------------------------------------------------------- CashStatsPort

    @Test
    void cash_stats_for_dashboard() {
        stored(100_000, T0, CashStatus.COLLECTED, shipperA, null);
        stored(150_000, T0, CashStatus.COLLECTED, shipperA, null);
        stored(400_000, T0, CashStatus.COLLECTED, shipperB, null);
        stored(260_000, T0, CashStatus.REMITTED, shipperA, T0.plusSeconds(3600));     // trong kỳ
        stored(115_000, T0, CashStatus.REMITTED, shipperB, T0.plusSeconds(7200));     // đúng mốc to → ngoài kỳ
        stored(888_000, T0, CashStatus.PENDING, null, null);
        stored(777_000, T0, CashStatus.VOIDED, null, null);

        assertThat(stats.outstanding()).isEqualTo(new CashTotal(3, 650_000));
        assertThat(stats.outstandingByShipper(10)).containsExactly(
                new ShipperCash(shipperB, 1, 400_000),
                new ShipperCash(shipperA, 2, 250_000));
        assertThat(stats.outstandingByShipper(1)).containsExactly(new ShipperCash(shipperB, 1, 400_000));
        assertThat(stats.outstandingByShipper(0)).isEmpty();

        assertThat(stats.remitted(T0.plusSeconds(3600), T0.plusSeconds(7200))).isEqualTo(new CashTotal(1, 260_000));
        assertThat(stats.remitted(T0, T0.plusSeconds(7201))).isEqualTo(new CashTotal(2, 375_000));
        assertThat(stats.remitted(T0.plusSeconds(9000), T0.plusSeconds(9999))).isEqualTo(new CashTotal(0, 0));
    }

    @Test
    void cash_stats_on_empty_table_are_zero() {
        assertThat(stats.outstanding()).isEqualTo(new CashTotal(0, 0));
        assertThat(stats.outstandingByShipper(10)).isEmpty();
        assertThat(stats.remitted(T0, T0.plusSeconds(1))).isEqualTo(new CashTotal(0, 0));
    }
}
