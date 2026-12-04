package com.bookstore.catalog;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Cổng đọc sách cho ordering, inventory. Chủ: catalog (Dev 2). */
public interface BookQueryPort {

    /**
     * Sách theo danh sách id, gồm cả sách đang ẩn ({@code active = false}).
     * Id không tồn tại thì không có trong map.
     */
    Map<UUID, BookSnapshot> findByIds(Collection<UUID> bookIds);

    boolean exists(UUID bookId);
}
