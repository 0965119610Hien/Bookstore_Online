package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.application.query.ReferenceQueries;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JpaReferenceQueries implements ReferenceQueries {
    private static final Sort BY_NAME = Sort.by("name", "id");
    private final AuthorJpaRepository authors;
    private final PublisherJpaRepository publishers;
    private final CategoryJpaRepository categories;

    JpaReferenceQueries(AuthorJpaRepository authors, PublisherJpaRepository publishers,
                        CategoryJpaRepository categories) {
        this.authors = authors;
        this.publishers = publishers;
        this.categories = categories;
    }

    @Override
    public List<AuthorView> authors() {
        return authors.findAll(BY_NAME).stream().map(JpaReferenceQueries::authorView).toList();
    }

    @Override
    public List<PublisherView> publishers() {
        return publishers.findAll(BY_NAME).stream().map(JpaReferenceQueries::publisherView).toList();
    }

    @Override
    public List<CategoryView> categories() {
        return categories.findAll(BY_NAME).stream().map(JpaReferenceQueries::categoryView).toList();
    }

    @Override
    public Optional<AuthorView> findAuthor(UUID id) {
        return authors.findById(id).map(JpaReferenceQueries::authorView);
    }

    @Override
    public Optional<PublisherView> findPublisher(UUID id) {
        return publishers.findById(id).map(JpaReferenceQueries::publisherView);
    }

    @Override
    public Optional<CategoryView> findCategory(UUID id) {
        return categories.findById(id).map(JpaReferenceQueries::categoryView);
    }

    private static AuthorView authorView(AuthorJpaEntity entity) {
        return new AuthorView(entity.id, entity.name, entity.bio);
    }

    private static PublisherView publisherView(PublisherJpaEntity entity) {
        return new PublisherView(entity.id, entity.name);
    }

    private static CategoryView categoryView(CategoryJpaEntity entity) {
        return new CategoryView(entity.id, entity.name, entity.slug, entity.parentId);
    }
}
