package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.domain.Book;
import com.bookstore.catalog.domain.BookRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaBookRepository implements BookRepository {
    private final BookJpaRepository jpa;

    JpaBookRepository(BookJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Book> findById(UUID id) {
        return jpa.findById(id).map(BookMapper::toDomain);
    }

    @Override
    public boolean lockById(UUID id) {
        return jpa.findLockedById(id).isPresent();
    }

    @Override
    public void save(Book book) {
        jpa.save(BookMapper.toEntity(book));
    }
}
