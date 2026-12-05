package com.bookstore.delivery;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.LinkedHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dữ liệu mẫu (V9) của phần Dev 4: chuyến giao, tiền COD và số liệu dashboard phải khớp đúng quy tắc nghiệp vụ
 * (trạng thái đơn ↔ chuyến giao ↔ tiền, đúng shipper, đúng số tiền, có nhật ký nộp tiền), và đủ trạng thái để mọi
 * màn hình của shipper, NVBH, Admin đều có dữ liệu ngay sau khi dựng DB.
 */
class CodSeedDataTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        POSTGRES.start();
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    static long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void deliveries_and_cash_follow_the_order_lifecycle() {
        var mustBeZero = new LinkedHashMap<String, String>();
        mustBeZero.put("trạng thái chuyến giao khớp trạng thái đơn", """
                SELECT count(*) FROM delivery.deliveries d JOIN ordering.orders o ON o.id = d.order_id
                WHERE d.status <> CASE o.status WHEN 'CONFIRMED' THEN 'AWAITING_PICKUP' WHEN 'SHIPPING' THEN 'IN_TRANSIT'
                                                ELSE o.status END""");
        mustBeZero.put("trạng thái tiền khớp trạng thái đơn", """
                SELECT count(*) FROM payment.cash_payments p JOIN ordering.orders o ON o.id = p.order_id
                WHERE NOT ((o.status IN ('CONFIRMED', 'SHIPPING') AND p.status = 'PENDING')
                        OR (o.status = 'DELIVERED' AND p.status IN ('COLLECTED', 'REMITTED'))
                        OR (o.status IN ('RETURNED', 'FAILED', 'CANCELLED') AND p.status = 'VOIDED'))""");
        mustBeZero.put("chuyến giao đúng shipper, mã đơn, tiền COD của đơn", """
                SELECT count(*) FROM delivery.deliveries d JOIN ordering.orders o ON o.id = d.order_id
                WHERE d.shipper_id <> o.shipper_id OR d.order_no <> o.order_no OR d.cod_amount <> o.total""");
        mustBeZero.put("người thu tiền là shipper của đơn", """
                SELECT count(*) FROM payment.cash_payments p JOIN ordering.orders o ON o.id = p.order_id
                WHERE p.status IN ('COLLECTED', 'REMITTED') AND p.collected_by <> o.shipper_id""");
        mustBeZero.put("đơn chưa từng xác nhận không có chuyến giao hay khoản thu", """
                SELECT count(*) FROM ordering.orders o WHERE o.confirmed_at IS NULL
                  AND (EXISTS (SELECT 1 FROM delivery.deliveries d WHERE d.order_id = o.id)
                    OR EXISTS (SELECT 1 FROM payment.cash_payments p WHERE p.order_id = o.id))""");
        mustBeZero.put("mỗi khoản đã nộp có đúng một nhật ký CASH_REMITTED", """
                SELECT count(*) FROM payment.cash_payments p WHERE p.status = 'REMITTED'
                  AND (SELECT count(*) FROM shared.audit_logs a WHERE a.action = 'CASH_REMITTED'
                       AND a.entity = 'CashPayment' AND a.entity_id = p.id::text) <> 1""");
        mustBeZero.put("nhật ký nộp tiền chỉ cho khoản đã nộp", """
                SELECT count(*) FROM shared.audit_logs a WHERE a.action = 'CASH_REMITTED' AND NOT EXISTS
                  (SELECT 1 FROM payment.cash_payments p WHERE p.id::text = a.entity_id AND p.status = 'REMITTED')""");
        mustBeZero.put("mốc thời gian chuyến giao đúng thứ tự", """
                SELECT count(*) FROM delivery.deliveries
                WHERE picked_up_at < assigned_at OR delivered_at < picked_up_at OR closed_at < assigned_at""");
        mustBeZero.put("nộp tiền sau khi thu", """
                SELECT count(*) FROM payment.cash_payments WHERE remitted_at < collected_at""");
        mustBeZero.forEach((rule, sql) -> assertThat(count(sql)).as(rule).isZero());
    }

    @Test
    void every_screen_of_dev4_has_data() {
        assertThat(jdbc.queryForList("SELECT DISTINCT status FROM delivery.deliveries", String.class))
                .as("đủ 6 trạng thái giao hàng")
                .containsExactlyInAnyOrder("AWAITING_PICKUP", "IN_TRANSIT", "DELIVERED", "RETURNED", "FAILED", "CANCELLED");
        assertThat(jdbc.queryForList("SELECT DISTINCT status FROM payment.cash_payments", String.class))
                .as("đủ 4 trạng thái tiền COD")
                .containsExactlyInAnyOrder("PENDING", "COLLECTED", "REMITTED", "VOIDED");

        // Shipper demo đăng nhập là thấy đủ 6 trạng thái
        assertThat(jdbc.queryForList("""
                SELECT DISTINCT d.status FROM delivery.deliveries d JOIN identity.accounts a ON a.id = d.shipper_id
                WHERE a.email = 'shipper@bookstore.vn'""", String.class)).hasSize(6);
        // Trang Tiền COD: ít nhất 2 shipper đang giữ tiền
        assertThat(count("SELECT count(DISTINCT collected_by) FROM payment.cash_payments WHERE status = 'COLLECTED'"))
                .isGreaterThanOrEqualTo(2);
        // Dashboard 30 ngày mặc định: có doanh thu, có tiền đã nộp
        assertThat(count("SELECT count(*) FROM ordering.orders WHERE status = 'DELIVERED' AND delivered_at >= now() - interval '30 days'"))
                .isPositive();
        assertThat(count("SELECT count(*) FROM payment.cash_payments WHERE remitted_at >= now() - interval '30 days'"))
                .isPositive();
        // Dashboard: có sách đang bán sắp hết (số bán được <= 5, kể cả chưa từng nhập kho) và có sách đã ẩn
        assertThat(count("""
                SELECT count(*) FROM catalog.books b LEFT JOIN inventory.stock_items s ON s.book_id = b.id
                WHERE b.status = 'ACTIVE' AND coalesce(s.on_hand - s.reserved, 0) <= 5""")).isPositive();
        assertThat(count("SELECT count(*) FROM catalog.books WHERE status = 'HIDDEN'")).isPositive();
    }
}
