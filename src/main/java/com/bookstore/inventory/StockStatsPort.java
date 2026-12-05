package com.bookstore.inventory;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Số liệu tồn kho chỉ đọc cho dashboard. Chủ: inventory (Dev 2). */
public interface StockStatsPort {
    /**
     * Trong {@code bookIds}, các sách có số bán được ({@code on_hand - reserved}) nhỏ hơn hoặc bằng {@code threshold},
     * ít nhất trước (bằng nhau thì theo {@code bookId}). Sách chưa có dòng kho tính là 0 (hết hàng).
     * Danh sách rỗng thì kết quả rỗng.
     */
    List<LowStockItem> lowStock(Collection<UUID> bookIds, int threshold);
}
