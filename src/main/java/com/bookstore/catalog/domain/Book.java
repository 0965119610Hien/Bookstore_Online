package com.bookstore.catalog.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Book(UUID id, BookDetails details, BookStatus status, BigDecimal ratingAvg, int ratingCount,
                   Instant createdAt, Instant updatedAt, Integer version) {

    public static Book create(BookDetails details, Instant now) {
        return new Book(UUID.randomUUID(), details.validated(), BookStatus.ACTIVE, BigDecimal.ZERO, 0, now, now, null);
    }

    public Book edit(BookDetails details, Instant now) {
        return new Book(id, details.validated(), status, ratingAvg, ratingCount, createdAt, now, version);
    }

    public Book changeVisibility(BookStatus target, Instant now) {
        if (target == status) {
            return this;
        }
        return new Book(id, details, target, ratingAvg, ratingCount, createdAt, now, version);
    }

    public Book withRating(BigDecimal average, int count) {
        if (ratingAvg.compareTo(average) == 0 && ratingCount == count) {
            return this;
        }
        return new Book(id, details, status, average, count, createdAt, updatedAt, version);
    }
}
