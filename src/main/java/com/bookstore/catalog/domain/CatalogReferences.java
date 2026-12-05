package com.bookstore.catalog.domain;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface CatalogReferences {
    Optional<Author> findAuthor(UUID id);
    Optional<Publisher> findPublisher(UUID id);
    Optional<Category> findCategory(UUID id);

    boolean authorsExist(Collection<UUID> ids);
    boolean categoriesExist(Collection<UUID> ids);
    boolean publisherExists(UUID id);

    void saveAuthor(Author author);
    void savePublisher(Publisher publisher);
    void saveCategory(Category category);

    void deleteAuthor(UUID id);
    void deletePublisher(UUID id);
    void deleteCategory(UUID id);
}
