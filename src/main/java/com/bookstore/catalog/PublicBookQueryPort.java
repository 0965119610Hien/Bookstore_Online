package com.bookstore.catalog;

import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Cổng đọc sách đang bán cho Inventory. Danh sách UUID là điều kiện lọc trước phân trang. */
public interface PublicBookQueryPort {
    record Filter(String keyword, UUID categoryId, Long minPrice, Long maxPrice) {}

    /** UUID được phép xuất hiện. Null bỏ điều kiện theo UUID, tập rỗng cho kết quả rỗng. */
    Page<BookView> search(Filter filter, Set<UUID> eligibleBookIds, Pageable pageable);

    BookView getPublicBook(String slug);
}
