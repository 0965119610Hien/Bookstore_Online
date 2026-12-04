package com.bookstore.payment.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class PaymentPages {
    static final int MAX_SIZE = 100;

    private PaymentPages() {
    }

    /** Trang bắt đầu từ 0, tối đa 100 dòng (khớp giới hạn xác nhận theo lô), khoản mới tạo trước. */
    static Pageable newestFirst(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
