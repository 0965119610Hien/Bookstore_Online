package com.bookstore.catalog.application;

import com.bookstore.catalog.BookRatingPort;
import com.bookstore.catalog.domain.BookRepository;
import com.bookstore.shared.domain.DomainException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
class BookRatingService implements BookRatingPort {
    private final BookRepository books;

    BookRatingService(BookRepository books) {
        this.books = books;
    }

    @Override
    public void lockBook(UUID bookId) {
        if (!books.lockById(bookId)) {
            throw bookMissing();
        }
    }

    @Override
    public void updateRating(UUID bookId, BigDecimal average, int count) {
        var book = books.findById(bookId).orElseThrow(BookRatingService::bookMissing);
        var updated = book.withRating(average, count);
        if (updated != book) {
            books.save(updated);
        }
    }

    private static DomainException bookMissing() {
        return new DomainException("BOOK_NOT_FOUND", "Không tìm thấy sách");
    }
}
