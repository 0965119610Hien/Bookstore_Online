package com.bookstore.inventory;

import java.util.UUID;

/** Một sách sắp hết: {@code available = onHand - reserved}. Sách chưa từng nhập kho có cả ba số bằng 0. */
public record LowStockItem(UUID bookId, int onHand, int reserved, int available) {
}
