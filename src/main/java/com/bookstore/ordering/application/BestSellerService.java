package com.bookstore.ordering.application;

import com.bookstore.inventory.StockReservationPort;
import com.bookstore.ordering.OrderStatsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Sách bán chạy công khai: lấy số đã bán từ {@link OrderStatsPort} (đơn DELIVERED), ghép thông tin hiện tại
 * của catalog và số còn bán được của inventory. Sách đã ẩn hoặc không còn trong catalog bị bỏ qua.
 */
@Service
@Transactional(readOnly = true)
public class BestSellerService {
    public static final int MAX_LIMIT = 20;
    /** Lấy dư để còn đủ {@code limit} cuốn sau khi bỏ sách đã ẩn. */
    private static final int OVERFETCH = 2;

    private final OrderStatsPort stats;
    private final CatalogTranslator catalog;
    private final StockReservationPort stock;
    private final Clock clock;

    public BestSellerService(OrderStatsPort stats, CatalogTranslator catalog, StockReservationPort stock, Clock clock) {
        this.stats = stats;
        this.catalog = catalog;
        this.stock = stock;
        this.clock = clock;
    }

    /** @param days chỉ tính đơn giao trong {@code days} ngày gần nhất; null là mọi thời gian. */
    public List<BestSellerView> top(int limit, Integer days) {
        int size = Math.clamp(limit, 1, MAX_LIMIT);
        var now = clock.instant();
        var from = days == null ? Instant.EPOCH : now.minus(Duration.ofDays(Math.clamp(days, 1, 3650)));
        var sold = stats.bestSellers(from, now, size * OVERFETCH);
        if (sold.isEmpty()) {
            return List.of();
        }
        var ids = sold.stream().map(b -> b.bookId()).toList();
        var books = catalog.snapshots(ids);
        var available = stock.availableQuantities(ids);
        return sold.stream()
                .filter(b -> books.containsKey(b.bookId()) && books.get(b.bookId()).active())
                .limit(size)
                .map(b -> {
                    var book = books.get(b.bookId());
                    return new BestSellerView(book.id(), book.title(), book.slug(), book.coverUrl(), book.price(),
                            b.quantity(), available.getOrDefault(book.id(), 0));
                })
                .toList();
    }
}
