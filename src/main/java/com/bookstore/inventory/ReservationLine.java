package com.bookstore.inventory;

import java.util.UUID;

/** Một dòng cần giữ chỗ: sách nào, bao nhiêu cuốn (luôn > 0). */
public record ReservationLine(UUID bookId, int quantity) {
}
