package com.bookstore.catalog.application;

import com.bookstore.catalog.domain.BookDetails;
import java.util.Set;
import java.util.UUID;

public record BookCommand(String isbn, String title, String slug, String description, long price, String coverUrl,
                          UUID publisherId, Short publishYear, Integer pages, Set<UUID> authorIds,
                          Set<UUID> categoryIds) {
    BookDetails toDetails() {
        return new BookDetails(isbn, title, slug, description, price, coverUrl, publisherId, publishYear, pages,
                authorIds, categoryIds);
    }
}
