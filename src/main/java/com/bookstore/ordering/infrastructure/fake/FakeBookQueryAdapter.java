package com.bookstore.ordering.infrastructure.fake;

import com.bookstore.catalog.BookQueryPort;
import com.bookstore.catalog.BookSnapshot;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Vài cuốn sách cố định. Cuốn "Sách đã ngừng bán" để thử luồng sách bị ẩn. */
@Component
@Profile("fake-ports")
class FakeBookQueryAdapter implements BookQueryPort {
    static final List<BookSnapshot> BOOKS = List.of(
            book("00000000-0000-0000-0000-00000000b001", "Dế Mèn phiêu lưu ký", "de-men-phieu-luu-ky", 85_000, true),
            book("00000000-0000-0000-0000-00000000b002", "Tắt đèn", "tat-den", 60_000, true),
            book("00000000-0000-0000-0000-00000000b003", "Số đỏ", "so-do", 72_000, true),
            book("00000000-0000-0000-0000-00000000b004", "Nhà giả kim", "nha-gia-kim", 79_000, true),
            book("00000000-0000-0000-0000-00000000b005", "Đắc nhân tâm", "dac-nhan-tam", 120_000, true),
            book("00000000-0000-0000-0000-00000000b006", "Sách đã ngừng bán", "sach-da-ngung-ban", 50_000, false));

    private static final Map<UUID, BookSnapshot> BY_ID =
            BOOKS.stream().collect(Collectors.toMap(BookSnapshot::id, Function.identity()));

    private static BookSnapshot book(String id, String title, String slug, long price, boolean active) {
        return new BookSnapshot(UUID.fromString(id), title, slug, null, price, active);
    }

    @Override
    public Map<UUID, BookSnapshot> findByIds(Collection<UUID> bookIds) {
        return bookIds.stream().filter(BY_ID::containsKey).distinct()
                .collect(Collectors.toMap(Function.identity(), BY_ID::get));
    }

    @Override
    public boolean exists(UUID bookId) {
        return BY_ID.containsKey(bookId);
    }
}
