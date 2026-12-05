package com.bookstore.dashboard;

import com.bookstore.catalog.BookStatsPort;
import com.bookstore.codsupport.CodIntegrationTestBase;
import com.bookstore.inventory.LowStockItem;
import com.bookstore.inventory.StockStatsPort;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Hai cổng thống kê của Dev 2 ({@link BookStatsPort}, {@link StockStatsPort}) trên PostgreSQL thật, và khối
 * "đầu sách, sách sắp hết" của dashboard. Sách tạo qua API của NVBH; DB dùng chung cho cả lượt test nên chỉ so
 * chênh lệch hoặc hỏi đúng các sách vừa tạo.
 */
class DashboardStockIntegrationTest extends CodIntegrationTestBase {
    @Autowired BookStatsPort bookStats;
    @Autowired StockStatsPort stockStats;

    @Test
    void low_stock_uses_available_quantity_and_counts_never_imported_books_as_zero() throws Exception {
        var neverImported = createBookInStock("Chưa nhập kho", 50_000, 0);
        var two = createBookInStock("Còn hai cuốn", 60_000, 2);
        var plenty = createBookInStock("Còn nhiều", 70_000, 40);
        var reserved = placeOrder(); // sách 5 cuốn, đơn PENDING giữ 1 → còn bán được 4
        var reservedBook = UUID.fromString(reserved.bookId());

        var low = stockStats.lowStock(List.of(plenty, two, neverImported, reservedBook), 4);

        assertThat(low).containsExactly(
                new LowStockItem(neverImported, 0, 0, 0),
                new LowStockItem(two, 2, 0, 2),
                new LowStockItem(reservedBook, 5, 1, 4));
        assertThat(stockStats.lowStock(List.of(plenty, two), 1)).isEmpty();
        assertThat(stockStats.lowStock(List.of(), 5)).isEmpty();
    }

    @Test
    void book_stats_count_active_and_hidden_and_list_only_active_ids() throws Exception {
        var before = bookStats.countByStatus();
        var shown = createBookInStock("Đang bán", 50_000, 3);
        var hidden = createBookInStock("Sắp ẩn", 50_000, 3);
        hideBook(hidden);

        var after = bookStats.countByStatus();
        assertThat(after).containsOnlyKeys("ACTIVE", "HIDDEN");
        assertThat(after.get("ACTIVE") - before.get("ACTIVE")).isEqualTo(1);
        assertThat(after.get("HIDDEN") - before.get("HIDDEN")).isEqualTo(1);
        assertThat(bookStats.activeBookIds()).contains(shown).doesNotContain(hidden);
    }

    @Test
    void admin_dashboard_shows_book_counts_and_low_stock_block() throws Exception {
        var empty = createBookInStock("Hết hàng cho dashboard", 50_000, 0);
        var hiddenEmpty = createBookInStock("Đã ẩn, hết hàng", 50_000, 0);
        hideBook(hiddenEmpty);
        var admin = newUser("ADMIN");

        JsonNode stock = bodyOf(getJson("/api/admin/dashboard?top=50&lowStockThreshold=0", admin.token())
                .andExpect(status().isOk())).get("stock");

        var counts = bookStats.countByStatus();
        var expectedLow = stockStats.lowStock(bookStats.activeBookIds(), 0);
        assertThat(stock.get("activeBooks").asLong()).isEqualTo(counts.get("ACTIVE"));
        assertThat(stock.get("hiddenBooks").asLong()).isEqualTo(counts.get("HIDDEN"));
        assertThat(stock.get("lowStockThreshold").asInt()).isZero();
        assertThat(stock.get("lowStockCount").asLong()).isEqualTo(expectedLow.size());
        assertThat(expectedLow).extracting(LowStockItem::bookId).contains(empty).doesNotContain(hiddenEmpty);

        var rows = stock.get("lowStock");
        assertThat(rows.size()).isEqualTo(Math.min(50, expectedLow.size()));
        for (JsonNode row : rows) {
            assertThat(row.get("available").asInt()).isZero();
            assertThat(row.get("title").asText()).isNotBlank();
            assertThat(row.get("bookId").asText()).isNotEqualTo(hiddenEmpty.toString());
        }
    }

    @Test
    void dashboard_stock_is_admin_only() throws Exception {
        getJson("/api/admin/dashboard?lowStockThreshold=3", accessTokenFor("SALES_STAFF")).andExpect(status().isForbidden());
    }
}
