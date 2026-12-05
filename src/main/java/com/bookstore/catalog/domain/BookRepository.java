package com.bookstore.catalog.domain;

import java.util.Optional;
import java.util.UUID;

public interface BookRepository {
    Optional<Book> findById(UUID id);
    boolean lockById(UUID id);
    void save(Book book);
}
