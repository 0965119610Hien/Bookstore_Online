package com.bookstore.catalog;

import java.math.BigDecimal;
import java.util.UUID;

/** Cổng dành cho Review. Cả hai thao tác tham gia giao dịch của bên gọi. */
public interface BookRatingPort {
    /** Khóa sách trước khi ghi và tính lại các đánh giá của sách. */
    void lockBook(UUID bookId);

    void updateRating(UUID bookId, BigDecimal average, int count);
}
