package com.bookstore.ordering;

import java.util.UUID;

/** Sách bán chạy, tính trên đơn DELIVERED. {@code title} là tên sách lúc đặt (ảnh chụp trong dòng đơn). */
public record BestSellingBook(UUID bookId, String title, long quantity, long revenue) {
}
