package com.bookstore.ordering;

import java.util.UUID;

/** Một dòng đơn đã giao thành công, cho review biết sách nào được đánh giá. */
public record PurchasedLine(UUID orderLineId, UUID orderId, UUID bookId) {
}
