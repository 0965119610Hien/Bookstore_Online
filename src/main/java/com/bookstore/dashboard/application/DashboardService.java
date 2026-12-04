package com.bookstore.dashboard.application;

import com.bookstore.ordering.OrderStatsPort;
import com.bookstore.payment.CashStatsPort;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;

/**
 * Ghép số liệu chỉ đọc từ các cổng thống kê ({@link OrderStatsPort} của ordering, {@link CashStatsPort} của
 * payment). Dashboard không có bảng riêng và không ghi gì.
 * <p>
 * Khoảng ngày tính theo giờ Việt Nam: ngày {@code from} đến hết ngày {@code to}, đổi sang [start, end) cho các cổng.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 366;
    public static final int DEFAULT_TOP = 10;
    public static final int MAX_TOP = 50;

    private final OrderStatsPort orders;
    private final CashStatsPort cash;
    private final Clock clock;

    public DashboardService(OrderStatsPort orders, CashStatsPort cash, Clock clock) {
        this.orders = orders;
        this.cash = cash;
        this.clock = clock;
    }

    /**
     * @param from ngày đầu (tính cả); null = {@code to} lùi 29 ngày (30 ngày gần nhất)
     * @param to   ngày cuối (tính cả); null = hôm nay
     * @param top  số sách bán chạy và số shipper tối đa; null = 10, giới hạn 1..50
     */
    public DashboardView overview(LocalDate from, LocalDate to, Integer top) {
        var now = clock.instant();
        var lastDay = to != null ? to : LocalDate.ofInstant(now, ZONE);
        var firstDay = from != null ? from : lastDay.minusDays(DEFAULT_DAYS - 1);
        if (firstDay.isAfter(lastDay)) {
            throw new DomainException("DASHBOARD_RANGE_INVALID", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
        }
        if (ChronoUnit.DAYS.between(firstDay, lastDay) + 1 > MAX_DAYS) {
            throw new DomainException("DASHBOARD_RANGE_INVALID", "Chỉ xem được tối đa " + MAX_DAYS + " ngày một lần");
        }
        int limit = top == null ? DEFAULT_TOP : Math.clamp(top, 1, MAX_TOP);
        var start = firstDay.atStartOfDay(ZONE).toInstant();
        var end = lastDay.plusDays(1).atStartOfDay(ZONE).toInstant();

        var revenue = orders.revenue(start, end);
        var bestSellers = orders.bestSellers(start, end, limit).stream()
                .map(b -> new DashboardView.BestSeller(b.bookId(), b.title(), b.quantity(), b.revenue()))
                .toList();
        var outstanding = cash.outstanding();
        var remitted = cash.remitted(start, end);
        var byShipper = cash.outstandingByShipper(limit).stream()
                .map(s -> new DashboardView.ShipperCash(s.shipperId(), s.count(), s.amount()))
                .toList();

        return new DashboardView(
                new DashboardView.Range(firstDay, lastDay, start, end, ZONE.getId()),
                new DashboardView.Revenue(revenue.orderCount(), revenue.subtotal(), revenue.total()),
                new LinkedHashMap<>(orders.countByStatus()),
                bestSellers,
                new DashboardView.Cash(outstanding.count(), outstanding.amount(), remitted.count(), remitted.amount(),
                        byShipper),
                now);
    }
}
