package com.bookstore.catalog.application.query;

import com.bookstore.catalog.BookView;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface BookQueries {
    Page<BookView> search(BookSearch search, Pageable pageable);
    Optional<BookView> findPublicBySlug(String slug);
    Optional<BookView> findById(UUID id);

}
