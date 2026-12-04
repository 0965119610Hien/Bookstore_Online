package com.bookstore.ordering.application;

import com.bookstore.catalog.BookQueryPort;
import com.bookstore.catalog.BookSnapshot;
import com.bookstore.ordering.domain.order.BookOffer;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lớp chống "nhiễm" (ACL nhẹ): đọc sách từ catalog rồi dịch sang {@link BookOffer} của ordering,
 * để domain không phụ thuộc kiểu dữ liệu của catalog.
 */
@Component
class CatalogTranslator {
    private final BookQueryPort books;

    CatalogTranslator(BookQueryPort books) {
        this.books = books;
    }

    Map<UUID, BookSnapshot> snapshots(Collection<UUID> bookIds) {
        return bookIds.isEmpty() ? Map.of() : books.findByIds(bookIds);
    }

    static Map<UUID, BookOffer> offers(Map<UUID, BookSnapshot> snapshots) {
        return snapshots.values().stream().collect(Collectors.toMap(BookSnapshot::id,
                s -> new BookOffer(s.id(), s.title(), s.price(), s.active())));
    }
}
