package com.bookstore.catalog.infrastructure.persistence;

import com.bookstore.catalog.BookQueryPort;
import com.bookstore.catalog.BookSnapshot;
import com.bookstore.catalog.domain.BookStatus;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Adapter thật. Profile fake-ports tiếp tục phục vụ ordering cho đến mốc đổi sang kho thật. */
@Repository
@Profile("!fake-ports")
@Transactional(readOnly = true)
class JpaBookQueryPort implements BookQueryPort {
    private final BookJpaRepository books;

    JpaBookQueryPort(BookJpaRepository books) {
        this.books = books;
    }

    @Override
    public Map<UUID, BookSnapshot> findByIds(Collection<UUID> bookIds) {
        return books.findAllById(bookIds).stream().collect(Collectors.toUnmodifiableMap(
                entity -> entity.id, entity -> new BookSnapshot(entity.id, entity.title, entity.slug,
                        entity.coverUrl, entity.price, entity.status == BookStatus.ACTIVE)));
    }

    @Override
    public boolean exists(UUID bookId) {
        return books.existsById(bookId);
    }
}
