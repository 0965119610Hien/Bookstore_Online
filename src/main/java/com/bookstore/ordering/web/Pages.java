package com.bookstore.ordering.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class Pages {
    static final int MAX_SIZE = 50;

    private Pages() {
    }

    /** Trang bắt đầu từ 0, tối đa 50 dòng, mới nhất trước. */
    static Pageable newestFirst(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_SIZE), Sort.by(Sort.Direction.DESC, "placedAt"));
    }
}
