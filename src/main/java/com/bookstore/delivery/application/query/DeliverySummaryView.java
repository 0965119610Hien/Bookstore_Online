package com.bookstore.delivery.application.query;

import java.time.Instant;
import java.util.UUID;

/** Một dòng trong danh sách "Đơn được giao" của shipper. {@code status} là tên trạng thái (AWAITING_PICKUP...). */
public record DeliverySummaryView(UUID id, UUID orderId, String orderNo, String status, String receiverName,
                                  String receiverPhone, String address, long codAmount, Instant assignedAt,
                                  Instant pickedUpAt, Instant deliveredAt) {
}
