package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.Book;
import com.bookstore.catalog.domain.BookDetails;
import java.util.HashSet;

final class BookMapper {
    private BookMapper() {}

    static Book toDomain(BookJpaEntity entity) {
        var details = new BookDetails(entity.isbn, entity.title, entity.slug, entity.description, entity.price,
                entity.coverUrl, entity.publisherId, entity.publishYear, entity.pages, entity.authorIds, entity.categoryIds);
        return new Book(entity.id, details, entity.status, entity.ratingAvg, entity.ratingCount, entity.createdAt,
                entity.updatedAt, entity.version);
    }

    static BookJpaEntity toEntity(Book book) {
        var details = book.details();
        var entity = new BookJpaEntity();
        entity.id = book.id();
        entity.isbn = details.isbn();
        entity.title = details.title();
        entity.slug = details.slug();
        entity.description = details.description();
        entity.price = details.price();
        entity.coverUrl = details.coverUrl();
        entity.publisherId = details.publisherId();
        entity.publishYear = details.publishYear();
        entity.pages = details.pages();
        entity.status = book.status();
        entity.ratingAvg = book.ratingAvg();
        entity.ratingCount = book.ratingCount();
        entity.createdAt = book.createdAt();
        entity.updatedAt = book.updatedAt();
        entity.version = book.version();
        entity.authorIds = new HashSet<>(details.authorIds());
        entity.categoryIds = new HashSet<>(details.categoryIds());
        return entity;
    }
}
