package com.bookstore.dashboard.application;

import com.bookstore.ordering.BestSellingBook;
import com.bookstore.ordering.OrderRevenue;
import com.bookstore.catalog.BookQueryPort;
import com.bookstore.catalog.BookSnapshot;
import com.bookstore.catalog.BookStatsPort;
import com.bookstore.inventory.LowStockItem;
import com.bookstore.inventory.StockStatsPort;
import com.bookstore.ordering.OrderStatsPort;
import com.bookstore.payment.CashStatsPort;
import com.bookstore.payment.CashTotal;
import com.bookstore.payment.ShipperCash;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DashboardServiceTest {
    static final UUID BOOK = UUID.randomUUID();
    static final UUID SHIPPER = UUID.randomUUID();

    /** Cổng giả: ghi lại khoảng thời gian và giới hạn được gọi. */
    static final class FakeOrderStats implements OrderStatsPort {
        final List<Object> calls = new ArrayList<>();

        @Override
        public Map<String, Long> countByStatus() {
            var m = new LinkedHashMap<String, Long>();
            for (var s : List.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED", "RETURNED", "FAILED", "REJECTED",
                    "CANCELLED")) {
                m.put(s, 0L);
            }
            m.put("DELIVERED", 4L);
            m.put("PENDING", 2L);
            return m;
        }

        @Override
        public OrderRevenue revenue(Instant from, Instant to) {
            calls.add(List.of("revenue", from, to));
            return new OrderRevenue(4, 920_000, 1_040_000);
        }

        @Override
        public List<BestSellingBook> bestSellers(Instant from, Instant to, int limit) {
            calls.add(List.of("bestSellers", from, to, limit));
            return List.of(new BestSellingBook(BOOK, "Dế Mèn phiêu lưu ký", 8, 680_000));
        }
    }

    static final class FakeCashStats implements CashStatsPort {
        final List<Object> calls = new ArrayList<>();

        @Override
        public CashTotal outstanding() {
            return new CashTotal(3, 780_000);
        }

        @Override
        public List<ShipperCash> outstandingByShipper(int limit) {
            calls.add(List.of("byShipper", limit));
            return List.of(new ShipperCash(SHIPPER, 3, 780_000));
        }

        @Override
        public CashTotal remitted(Instant from, Instant to) {
            calls.add(List.of("remitted", from, to));
            return new CashTotal(1, 260_000);
        }
    }

    /** Catalog giả: 3 sách đang bán (A, B, C), 2 sách ẩn. */
    static final UUID BOOK_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID BOOK_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final UUID BOOK_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    static final class FakeBookStats implements BookStatsPort {
        @Override
        public Map<String, Long> countByStatus() {
            return Map.of("ACTIVE", 3L, "HIDDEN", 2L);
        }

        @Override
        public Set<UUID> activeBookIds() {
            return Set.of(BOOK_A, BOOK_B, BOOK_C);
        }
    }

    /** Kho giả: A còn 0 (chưa nhập), B còn 2, C còn 40; ghi lại tham số được gọi. */
    static final class FakeStockStats implements StockStatsPort {
        final List<Object> calls = new ArrayList<>();

        @Override
        public List<LowStockItem> lowStock(Collection<UUID> bookIds, int threshold) {
            calls.add(List.of(Set.copyOf(bookIds), threshold));
            return List.of(new LowStockItem(BOOK_A, 0, 0, 0), new LowStockItem(BOOK_B, 3, 1, 2), new LowStockItem(BOOK_C, 41, 1, 40))
                    .stream().filter(i -> bookIds.contains(i.bookId()) && i.available() <= threshold).toList();
        }
    }

    static final class FakeBooks implements BookQueryPort {
        final List<Collection<UUID>> calls = new ArrayList<>();

        @Override
        public Map<UUID, BookSnapshot> findByIds(Collection<UUID> bookIds) {
            calls.add(List.copyOf(bookIds));
            var all = Map.of(BOOK_A, new BookSnapshot(BOOK_A, "Sách A", "sach-a", null, 50_000, true),
                    BOOK_B, new BookSnapshot(BOOK_B, "Sách B", "sach-b", null, 60_000, true));
            var out = new LinkedHashMap<UUID, BookSnapshot>();
            bookIds.stream().filter(all::containsKey).forEach(id -> out.put(id, all.get(id)));
            return out;
        }

        @Override
        public boolean exists(UUID bookId) {
            return true;
        }
    }

    // 2026-12-04 23:30 giờ Việt Nam = 16:30 UTC: "hôm nay" phải là 04/12 theo giờ VN
    final MutableClock clock = MutableClock.at("2026-12-04T16:30:00Z");
    final FakeOrderStats orders = new FakeOrderStats();
    final FakeCashStats cash = new FakeCashStats();
    final FakeStockStats stock = new FakeStockStats();
    final FakeBooks books = new FakeBooks();
    final DashboardService service = new DashboardService(orders, cash, new FakeBookStats(), stock, books, clock);

    static String code(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void default_range_is_last_30_days_in_vietnam_time() {
        var view = service.overview(null, null, null);

        assertThat(view.range().from()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(view.range().to()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(view.range().zone()).isEqualTo("Asia/Ho_Chi_Minh");
        // 05/11 00:00 (UTC+7) = 04/11 17:00 UTC; hết ngày 04/12 = 04/12 17:00 UTC
        assertThat(view.range().start()).isEqualTo(Instant.parse("2026-11-04T17:00:00Z"));
        assertThat(view.range().end()).isEqualTo(Instant.parse("2026-12-04T17:00:00Z"));
        assertThat(orders.calls).contains(List.of("revenue", view.range().start(), view.range().end()),
                List.of("bestSellers", view.range().start(), view.range().end(), 10));
        assertThat(cash.calls).contains(List.of("remitted", view.range().start(), view.range().end()),
                List.of("byShipper", 10));
        assertThat(view.generatedAt()).isEqualTo(clock.instant());
    }

    @Test
    void combines_numbers_from_order_and_cash_ports() {
        var view = service.overview(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4), 5);

        assertThat(view.revenue()).isEqualTo(new DashboardView.Revenue(4, 920_000, 1_040_000));
        assertThat(view.ordersByStatus()).hasSize(8).containsEntry("DELIVERED", 4L).containsEntry("PENDING", 2L)
                .containsEntry("CANCELLED", 0L);
        assertThat(view.ordersByStatus().keySet()).startsWith("PENDING", "CONFIRMED", "SHIPPING");
        assertThat(view.bestSellers()).containsExactly(
                new DashboardView.BestSeller(BOOK, "Dế Mèn phiêu lưu ký", 8, 680_000));
        assertThat(view.cash()).isEqualTo(new DashboardView.Cash(3, 780_000, 1, 260_000,
                List.of(new DashboardView.ShipperCash(SHIPPER, 3, 780_000))));
        assertThat(orders.calls).contains(List.of("bestSellers", Instant.parse("2026-11-30T17:00:00Z"),
                Instant.parse("2026-12-04T17:00:00Z"), 5));
    }

    @Test
    void single_day_range_is_allowed() {
        var view = service.overview(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 4), null);
        assertThat(view.range().start()).isEqualTo(Instant.parse("2026-12-03T17:00:00Z"));
        assertThat(view.range().end()).isEqualTo(Instant.parse("2026-12-04T17:00:00Z"));
    }

    @Test
    void only_from_given_runs_until_today_and_only_to_given_goes_back_30_days() {
        assertThat(service.overview(LocalDate.of(2026, 12, 1), null, null).range().to())
                .isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(service.overview(null, LocalDate.of(2026, 6, 30), null).range().from())
                .isEqualTo(LocalDate.of(2026, 6, 1));
    }

    @Test
    void from_after_to_is_rejected() {
        assertThatThrownBy(() -> service.overview(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 4), null))
                .satisfies(e -> assertThat(code(e)).isEqualTo("DASHBOARD_RANGE_INVALID"));
        assertThat(orders.calls).isEmpty();
    }

    @Test
    void range_longer_than_366_days_is_rejected() {
        assertThat(service.overview(LocalDate.of(2025, 12, 5), LocalDate.of(2026, 12, 5), null).range().from())
                .isEqualTo(LocalDate.of(2025, 12, 5)); // đúng 366 ngày
        assertThatThrownBy(() -> service.overview(LocalDate.of(2025, 12, 4), LocalDate.of(2026, 12, 5), null))
                .satisfies(e -> assertThat(code(e)).isEqualTo("DASHBOARD_RANGE_INVALID"));
    }

    @Test
    void top_is_clamped_to_1_50() {
        service.overview(null, null, 0);
        service.overview(null, null, 500);
        assertThat(cash.calls).contains(List.of("byShipper", 1), List.of("byShipper", 50));
    }

    @Test
    void stock_block_counts_books_and_lists_low_stock_with_titles() {
        var view = service.overview(null, null, null, null);

        assertThat(view.stock().activeBooks()).isEqualTo(3);
        assertThat(view.stock().hiddenBooks()).isEqualTo(2);
        assertThat(view.stock().lowStockThreshold()).isEqualTo(5);
        assertThat(view.stock().lowStockCount()).isEqualTo(2);
        assertThat(view.stock().lowStock()).containsExactly(
                new DashboardView.LowStockBook(BOOK_A, "Sách A", 0, 0, 0),
                new DashboardView.LowStockBook(BOOK_B, "Sách B", 3, 1, 2));
        // chỉ hỏi kho về sách đang bán
        assertThat(stock.calls).containsExactly(List.of(Set.of(BOOK_A, BOOK_B, BOOK_C), 5));
    }

    @Test
    void low_stock_list_is_cut_to_top_but_count_is_total() {
        var view = service.overview(null, null, 1, 100);

        assertThat(view.stock().lowStockCount()).isEqualTo(3);
        assertThat(view.stock().lowStock()).extracting(DashboardView.LowStockBook::bookId).containsExactly(BOOK_A);
        assertThat(books.calls).containsExactly(List.of(BOOK_A)); // chỉ lấy tên cho sách được hiển thị
    }

    @Test
    void low_stock_threshold_defaults_to_5_and_is_clamped_to_0_1000() {
        service.overview(null, null, null);
        service.overview(null, null, null, -3);
        service.overview(null, null, null, 5000);
        assertThat(stock.calls.stream().map(c -> (Object) ((List<?>) c).get(1)).toList()).containsExactly(5, 0, 1000);
    }

    @Test
    void book_missing_in_catalog_keeps_row_with_null_title() {
        var view = service.overview(null, null, 50, 100);
        assertThat(view.stock().lowStock()).extracting(DashboardView.LowStockBook::title)
                .containsExactly("Sách A", "Sách B", null);
    }
}
