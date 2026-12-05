package com.bookstore.catalog;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Số liệu đầu sách chỉ đọc cho dashboard. Chủ: catalog (Dev 2). */
public interface BookStatsPort {
    /** Số đầu sách theo trạng thái, luôn đủ khóa {@code ACTIVE} và {@code HIDDEN} (kể cả 0). */
    Map<String, Long> countByStatus();

    /** Id mọi sách đang bán ({@code ACTIVE}), để đối chiếu tồn kho. */
    Set<UUID> activeBookIds();
}
