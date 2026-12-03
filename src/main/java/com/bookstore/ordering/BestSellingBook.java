package com.bookstore.ordering;

import java.util.UUID;

/** Sách bán chạy, tính trên đơn DELIVERED. {@code title} là tên lúc đặt gần nhất. */
public record BestSellingBook(UUID bookId, String title, long quantity, long revenue) {
}
