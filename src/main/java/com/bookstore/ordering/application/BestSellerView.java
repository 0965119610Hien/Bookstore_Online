package com.bookstore.ordering.application;

import java.util.UUID;

/**
 * Sách bán chạy cho trang chủ (công khai). Tên, slug, bìa, giá là thông tin hiện tại của catalog;
 * {@code soldQuantity} tính trên đơn đã giao.
 */
public record BestSellerView(UUID bookId, String title, String slug, String coverUrl, long price, long soldQuantity,
                             int availableQuantity) {
}
