package com.bookstore.ordering.domain.order;

import java.util.UUID;

/** Thông tin bán của một sách tại thời điểm đặt, đã dịch từ catalog sang ngôn ngữ của ordering. */
public record BookOffer(UUID bookId, String title, long unitPrice, boolean active) {
}
