package com.bookstore.inventory.infrastructure.persistence;

import com.bookstore.inventory.LowStockItem;
import com.bookstore.inventory.StockStatsPort;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Adapter PostgreSQL của {@link StockStatsPort}. */
@Repository
@Transactional(readOnly = true)
class JdbcStockStatsPort implements StockStatsPort {
    private final NamedParameterJdbcTemplate jdbc;

    JdbcStockStatsPort(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<LowStockItem> lowStock(Collection<UUID> bookIds, int threshold) {
        var ids = new LinkedHashSet<>(bookIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        var rows = new HashMap<UUID, int[]>();
        jdbc.query("SELECT book_id, on_hand, reserved FROM inventory.stock_items WHERE book_id IN (:ids)",
                Map.of("ids", ids),
                row -> {
                    rows.put(row.getObject("book_id", UUID.class), new int[] {row.getInt("on_hand"), row.getInt("reserved")});
                });
        return ids.stream()
                .map(id -> {
                    var level = rows.getOrDefault(id, new int[] {0, 0});
                    return new LowStockItem(id, level[0], level[1], level[0] - level[1]);
                })
                .filter(item -> item.available() <= threshold)
                .sorted(Comparator.comparingInt(LowStockItem::available).thenComparing(LowStockItem::bookId))
                .toList();
    }
}
