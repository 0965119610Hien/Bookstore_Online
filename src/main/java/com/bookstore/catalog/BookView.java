package com.bookstore.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookView(UUID id, String isbn, String title, String slug, String description, long price,
                       String coverUrl, NamedReference publisher, Short publishYear, Integer pages, String status,
                       BigDecimal ratingAvg, int ratingCount, Instant createdAt, Instant updatedAt,
                       List<NamedReference> authors, List<NamedReference> categories) {

    public record NamedReference(UUID id, String name) {}
}
