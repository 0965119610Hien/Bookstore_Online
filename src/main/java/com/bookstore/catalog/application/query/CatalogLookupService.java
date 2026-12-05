package com.bookstore.catalog.application.query;

import com.bookstore.catalog.BookView;
import com.bookstore.catalog.PublicBookQueryPort;
import com.bookstore.catalog.application.query.ReferenceQueries.AuthorView;
import com.bookstore.catalog.application.query.ReferenceQueries.CategoryView;
import com.bookstore.catalog.application.query.ReferenceQueries.PublisherView;
import com.bookstore.shared.domain.DomainException;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class CatalogLookupService implements PublicBookQueryPort {
    private final BookQueries books;
    private final ReferenceQueries references;

    public CatalogLookupService(BookQueries books, ReferenceQueries references) {
        this.books = books;
        this.references = references;
    }

    @Override
    public Page<BookView> search(Filter filter, Set<UUID> eligibleBookIds, Pageable pageable) {
        return books.search(new BookSearch(filter.keyword(), filter.categoryId(), filter.minPrice(), filter.maxPrice(),
                "ACTIVE", eligibleBookIds), pageable);
    }

    @Override
    public BookView getPublicBook(String slug) {
        return books.findPublicBySlug(slug).orElseThrow(CatalogLookupService::bookMissing);
    }

    public BookView getBook(UUID id) {
        return books.findById(id).orElseThrow(CatalogLookupService::bookMissing);
    }

    public AuthorView getAuthor(UUID id) {
        return references.findAuthor(id).orElseThrow(
                () -> new DomainException("AUTHOR_NOT_FOUND", "Không tìm thấy tác giả"));
    }

    public PublisherView getPublisher(UUID id) {
        return references.findPublisher(id).orElseThrow(
                () -> new DomainException("PUBLISHER_NOT_FOUND", "Không tìm thấy nhà xuất bản"));
    }

    public CategoryView getCategory(UUID id) {
        return references.findCategory(id).orElseThrow(
                () -> new DomainException("CATEGORY_NOT_FOUND", "Không tìm thấy danh mục"));
    }

    private static DomainException bookMissing() {
        return new DomainException("BOOK_NOT_FOUND", "Không tìm thấy sách");
    }
}
