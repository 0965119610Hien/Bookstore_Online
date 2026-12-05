package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.Author;
import com.bookstore.catalog.domain.Category;
import com.bookstore.catalog.domain.Publisher;

final class ReferenceMapper {
    private ReferenceMapper() {}

    static Author toDomain(AuthorJpaEntity entity) {
        return new Author(entity.id, entity.name, entity.bio, entity.version);
    }

    static Publisher toDomain(PublisherJpaEntity entity) {
        return new Publisher(entity.id, entity.name, entity.version);
    }

    static Category toDomain(CategoryJpaEntity entity) {
        return new Category(entity.id, entity.name, entity.slug, entity.parentId, entity.version);
    }

    static AuthorJpaEntity toEntity(Author author) {
        var entity = new AuthorJpaEntity();
        entity.id = author.id();
        entity.name = author.name();
        entity.bio = author.bio();
        entity.version = author.version();
        return entity;
    }

    static PublisherJpaEntity toEntity(Publisher publisher) {
        var entity = new PublisherJpaEntity();
        entity.id = publisher.id();
        entity.name = publisher.name();
        entity.version = publisher.version();
        return entity;
    }

    static CategoryJpaEntity toEntity(Category category) {
        var entity = new CategoryJpaEntity();
        entity.id = category.id();
        entity.name = category.name();
        entity.slug = category.slug();
        entity.parentId = category.parentId();
        entity.version = category.version();
        return entity;
    }
}
