package com.bookstore.catalog.application.query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReferenceQueries {
    record AuthorView(UUID id, String name, String bio) {}
    record PublisherView(UUID id, String name) {}
    record CategoryView(UUID id, String name, String slug, UUID parentId) {}

    List<AuthorView> authors();
    List<PublisherView> publishers();
    List<CategoryView> categories();

    Optional<AuthorView> findAuthor(UUID id);
    Optional<PublisherView> findPublisher(UUID id);
    Optional<CategoryView> findCategory(UUID id);

}
