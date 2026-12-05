package com.bookstore.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy đủ V0..V9 bằng Flyway trên PostgreSQL trống (test khác dừng ở V8): dữ liệu mẫu phải qua mọi ràng buộc,
 * mọi bảng nghiệp vụ có dữ liệu, và số liệu giữa các module khớp nhau.
 */
class SeedDataMigrationTest {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        POSTGRES.start();
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var result = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        assertThat(result.targetSchemaVersion).isEqualTo("9");
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    @Test
    void every_business_table_has_rows() {
        var tables = jdbc.queryForList("""
                SELECT table_schema || '.' || table_name FROM information_schema.tables
                WHERE table_type = 'BASE TABLE'
                  AND table_schema IN ('identity', 'profile', 'catalog', 'ordering', 'inventory', 'delivery', 'payment', 'review', 'shared')
                """, String.class);
        assertThat(tables).hasSizeGreaterThanOrEqualTo(22);
        for (var table : tables) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).as(table).isPositive();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalog.books", Long.class)).isEqualTo(100);
        // Trang cửa hàng không có ảnh bìa trông như dữ liệu lỗi
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catalog.books WHERE cover_url IS NULL", Long.class)).isZero();
        // Hàng đợi sự kiện của Spring Modulith phải trống, nếu không sự kiện sẽ bị phát lại khi khởi động
        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.event_publication", Long.class)).isZero();
    }

    @Test
    void cross_module_numbers_agree() {
        Map<String, String> mustBeZero = Map.of(
                "reserved khớp lượt giữ chỗ HELD", """
                        SELECT count(*) FROM inventory.stock_items s WHERE reserved <> coalesce((SELECT sum(quantity)
                          FROM inventory.stock_reservations r WHERE r.book_id = s.book_id AND r.status = 'HELD'), 0)""",
                "on_hand khớp sổ biến động", """
                        SELECT count(*) FROM inventory.stock_items s WHERE on_hand <> (SELECT coalesce(sum(CASE WHEN type IN
                          ('IMPORT', 'RETURN_IN', 'ADJUST_IN') THEN quantity ELSE -quantity END), 0)
                          FROM inventory.stock_movements m WHERE m.book_id = s.book_id)""",
                "đơn đã xác nhận có chuyến giao", """
                        SELECT count(*) FROM ordering.orders o WHERE o.confirmed_at IS NOT NULL
                          AND NOT EXISTS (SELECT 1 FROM delivery.deliveries d WHERE d.order_id = o.id AND d.order_no = o.order_no)""",
                "đơn đã xác nhận có khoản thu bằng tổng đơn", """
                        SELECT count(*) FROM ordering.orders o WHERE o.confirmed_at IS NOT NULL
                          AND NOT EXISTS (SELECT 1 FROM payment.cash_payments p WHERE p.order_id = o.id AND p.amount = o.total)""",
                "đánh giá thuộc dòng đơn đã giao của chính khách", """
                        SELECT count(*) FROM review.reviews r JOIN ordering.order_items i ON i.id = r.order_item_id
                          JOIN ordering.orders o ON o.id = i.order_id
                          WHERE o.status <> 'DELIVERED' OR o.customer_id <> r.user_id OR i.book_id <> r.book_id""",
                "trạng thái đơn khớp lịch sử", """
                        SELECT count(*) FROM ordering.orders o WHERE o.status <> (SELECT to_status FROM ordering.order_status_history h
                          WHERE h.order_id = o.id ORDER BY created_at DESC LIMIT 1)""",
                "điểm sách khớp đánh giá VISIBLE", """
                        SELECT count(*) FROM catalog.books b WHERE b.rating_count <> (SELECT count(*) FROM review.reviews r
                          WHERE r.book_id = b.id AND r.status = 'VISIBLE')""");
        mustBeZero.forEach((rule, sql) -> assertThat(jdbc.queryForObject(sql, Long.class)).as(rule).isZero());
        // Đơn mới đặt sau seed không trùng mã
        assertThat(jdbc.queryForObject("SELECT last_value FROM ordering.order_no_seq", Long.class))
                .isEqualTo(jdbc.queryForObject("SELECT count(*) FROM ordering.orders", Long.class));
    }

    @Test
    void sample_accounts_log_in_with_documented_passwords() {
        var encoder = new BCryptPasswordEncoder();
        Map.of("admin@bookstore.vn", "Admin@123", "sales@bookstore.vn", "Sales@123",
                "shipper@bookstore.vn", "Shipper@123", "customer@bookstore.vn", "Customer@123").forEach((email, password) ->
                assertThat(encoder.matches(password, jdbc.queryForObject(
                        "SELECT password_hash FROM identity.accounts WHERE email = ?", String.class, email))).as(email).isTrue());
    }
}
