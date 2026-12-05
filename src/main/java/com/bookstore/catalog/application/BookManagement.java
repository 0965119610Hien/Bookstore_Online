package com.bookstore.catalog.application;

import com.bookstore.catalog.domain.Book;
import com.bookstore.catalog.domain.BookDetails;
import com.bookstore.catalog.domain.BookRepository;
import com.bookstore.catalog.domain.BookStatus;
import com.bookstore.catalog.domain.CatalogReferences;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookManagement {
    private final BookRepository books;
    private final CatalogReferences references;
    private final Clock clock;

    public BookManagement(BookRepository books, CatalogReferences references, Clock clock) {
        this.books = books;
        this.references = references;
        this.clock = clock;
    }

    @Transactional
    public UUID create(BookCommand command) {
        var book = Book.create(command.toDetails(), clock.instant());
        saveWithReferences(book);
        return book.id();
    }

    @Transactional
    public void edit(UUID id, BookCommand command) {
        saveWithReferences(load(id).edit(command.toDetails(), clock.instant()));
    }

    @Transactional
    public void changeVisibility(UUID id, boolean visible) {
        var book = load(id);
        var changed = book.changeVisibility(visible ? BookStatus.ACTIVE : BookStatus.HIDDEN, clock.instant());
        if (changed != book) {
            books.save(changed);
        }
    }

    private void saveWithReferences(Book book) {
        BookDetails details = book.details();
        if (details.publisherId() != null && !references.publisherExists(details.publisherId())) {
            throw new DomainException("PUBLISHER_NOT_FOUND", "Không tìm thấy nhà xuất bản");
        }
        if (!references.authorsExist(details.authorIds())) {
            throw new DomainException("AUTHOR_NOT_FOUND", "Một hoặc nhiều tác giả không còn tồn tại");
        }
        if (!references.categoriesExist(details.categoryIds())) {
            throw new DomainException("CATEGORY_NOT_FOUND", "Một hoặc nhiều danh mục không còn tồn tại");
        }
        books.save(book);
    }

    private Book load(UUID id) {
        return books.findById(id).orElseThrow(
                () -> new DomainException("BOOK_NOT_FOUND", "Không tìm thấy sách"));
    }
}
