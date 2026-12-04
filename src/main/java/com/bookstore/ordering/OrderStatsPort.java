package com.bookstore.ordering;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Số liệu chỉ đọc cho dashboard (Dev 4). Chủ: ordering (Dev 3). Khoảng thời gian là [from, to). */
public interface OrderStatsPort {

    /** Số đơn theo trạng thái (khóa là tên trạng thái, đủ 8 trạng thái, kể cả 0). */
    Map<String, Long> countByStatus();

    OrderRevenue revenue(Instant from, Instant to);

    /** Sách bán chạy theo số lượng, nhiều nhất trước. */
    List<BestSellingBook> bestSellers(Instant from, Instant to, int limit);
}
