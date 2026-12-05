package com.bookstore.catalog.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class CatalogPages {
    private CatalogPages() {}

    static PageRequest newestFirst(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
    }
}
