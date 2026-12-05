package com.bookstore.catalog.application;

import com.bookstore.catalog.domain.Author;
import com.bookstore.catalog.domain.CatalogReferences;
import com.bookstore.catalog.domain.Category;
import com.bookstore.catalog.domain.Publisher;
import com.bookstore.shared.domain.DomainException;
import java.util.HashSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReferenceManagement {
    private final CatalogReferences references;
    private final CategoryHierarchyLock hierarchy;

    public ReferenceManagement(CatalogReferences references, CategoryHierarchyLock hierarchy) {
        this.references = references;
        this.hierarchy = hierarchy;
    }

    public UUID createAuthor(String name, String bio) {
        var author = Author.create(name, bio);
        references.saveAuthor(author);
        return author.id();
    }

    public void editAuthor(UUID id, String name, String bio) {
        var author = references.findAuthor(id).orElseThrow(
                () -> new DomainException("AUTHOR_NOT_FOUND", "Không tìm thấy tác giả"));
        references.saveAuthor(author.edit(name, bio));
    }

    public void deleteAuthor(UUID id) {
        references.findAuthor(id).orElseThrow(
                () -> new DomainException("AUTHOR_NOT_FOUND", "Không tìm thấy tác giả"));
        references.deleteAuthor(id);
    }

    public UUID createPublisher(String name) {
        var publisher = Publisher.create(name);
        references.savePublisher(publisher);
        return publisher.id();
    }

    public void editPublisher(UUID id, String name) {
        var publisher = references.findPublisher(id).orElseThrow(
                () -> new DomainException("PUBLISHER_NOT_FOUND", "Không tìm thấy nhà xuất bản"));
        references.savePublisher(publisher.rename(name));
    }

    public void deletePublisher(UUID id) {
        references.findPublisher(id).orElseThrow(
                () -> new DomainException("PUBLISHER_NOT_FOUND", "Không tìm thấy nhà xuất bản"));
        references.deletePublisher(id);
    }

    public UUID createCategory(String name, String slug, UUID parentId) {
        hierarchy.lock();
        var category = Category.create(name, slug, parentId);
        checkAncestry(category);
        references.saveCategory(category);
        return category.id();
    }

    public void editCategory(UUID id, String name, String slug, UUID parentId) {
        hierarchy.lock();
        var category = category(id).edit(name, slug, parentId);
        checkAncestry(category);
        references.saveCategory(category);
    }

    public void deleteCategory(UUID id) {
        hierarchy.lock();
        category(id);
        references.deleteCategory(id);
    }

    private void checkAncestry(Category category) {
        var seen = new HashSet<UUID>();
        seen.add(category.id());
        UUID parent = category.parentId();
        while (parent != null) {
            if (!seen.add(parent)) {
                throw new DomainException("CATEGORY_CYCLE", "Danh mục cha sẽ tạo vòng lặp");
            }
            parent = category(parent).parentId();
        }
    }

    private Category category(UUID id) {
        return references.findCategory(id).orElseThrow(
                () -> new DomainException("CATEGORY_NOT_FOUND", "Không tìm thấy danh mục"));
    }
}
