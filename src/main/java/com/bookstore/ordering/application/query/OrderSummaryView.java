package com.bookstore.ordering.application.query;

import java.time.Instant;
import java.util.UUID;

/** Một dòng trong danh sách đơn. {@code status} là tên trạng thái (PENDING, CONFIRMED...). */
public record OrderSummaryView(UUID id, String orderNo, String status, long total, long totalQuantity,
                               String receiverName, String receiverPhone, Instant placedAt) {
}
