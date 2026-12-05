package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.Author;
import com.bookstore.catalog.domain.CatalogReferences;
import com.bookstore.catalog.domain.Category;
import com.bookstore.catalog.domain.Publisher;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaCatalogReferences implements CatalogReferences {
    private final AuthorJpaRepository authors;
    private final PublisherJpaRepository publishers;
    private final CategoryJpaRepository categories;

    JpaCatalogReferences(AuthorJpaRepository authors, PublisherJpaRepository publishers,
                         CategoryJpaRepository categories) {
        this.authors = authors;
        this.publishers = publishers;
        this.categories = categories;
    }

    @Override
    public Optional<Author> findAuthor(UUID id) {
        return authors.findById(id).map(ReferenceMapper::toDomain);
    }

    @Override
    public Optional<Publisher> findPublisher(UUID id) {
        return publishers.findById(id).map(ReferenceMapper::toDomain);
    }

    @Override
    public Optional<Category> findCategory(UUID id) {
        return categories.findById(id).map(ReferenceMapper::toDomain);
    }

    @Override
    public boolean authorsExist(Collection<UUID> ids) {
        return ids.isEmpty() || authors.findAllById(ids).size() == ids.size();
    }

    @Override
    public boolean categoriesExist(Collection<UUID> ids) {
        return ids.isEmpty() || categories.findAllById(ids).size() == ids.size();
    }

    @Override
    public boolean publisherExists(UUID id) {
        return publishers.existsById(id);
    }

    @Override
    public void saveAuthor(Author author) {
        authors.save(ReferenceMapper.toEntity(author));
    }

    @Override
    public void savePublisher(Publisher publisher) {
        publishers.save(ReferenceMapper.toEntity(publisher));
    }

    @Override
    public void saveCategory(Category category) {
        categories.save(ReferenceMapper.toEntity(category));
    }

    @Override
    public void deleteAuthor(UUID id) {
        authors.deleteById(id);
    }

    @Override
    public void deletePublisher(UUID id) {
        publishers.deleteById(id);
    }

    @Override
    public void deleteCategory(UUID id) {
        categories.deleteById(id);
    }
}
