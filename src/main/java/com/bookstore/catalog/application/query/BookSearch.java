package com.bookstore.catalog.application.query;

import com.bookstore.shared.domain.DomainException;
import java.util.Set;
import java.util.UUID;

public record BookSearch(String keyword, UUID categoryId, Long minPrice, Long maxPrice, String status,
                         Set<UUID> eligibleBookIds) {
    public BookSearch(String keyword, UUID categoryId, Long minPrice, Long maxPrice, String status) {
        this(keyword, categoryId, minPrice, maxPrice, status, null);
    }

    public BookSearch {
        if ((minPrice != null && minPrice < 0) || (maxPrice != null && maxPrice < 0)
                || (minPrice != null && maxPrice != null && minPrice > maxPrice)) {
            throw new DomainException("CATALOG_PRICE_RANGE_INVALID", "Khoảng giá không hợp lệ");
        }
    }
}
