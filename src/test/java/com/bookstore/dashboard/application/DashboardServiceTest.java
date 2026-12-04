package com.bookstore.dashboard.application;

import com.bookstore.ordering.BestSellingBook;
import com.bookstore.ordering.OrderRevenue;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    // 2026-12-04 23:30 giờ Việt Nam = 16:30 UTC: "hôm nay" phải là 04/12 theo giờ VN
    final MutableClock clock = MutableClock.at("2026-12-04T16:30:00Z");
    final FakeOrderStats orders = new FakeOrderStats();
    final FakeCashStats cash = new FakeCashStats();
    final DashboardService service = new DashboardService(orders, cash, clock);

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
}
