package com.bookstore.ordering;

import java.util.Optional;
import java.util.UUID;

/** Cổng cho review (Dev 2) kiểm tra quyền đánh giá. Chủ: ordering (Dev 3). */
public interface PurchaseVerifierPort {

    /** true nếu dòng đơn thuộc đơn của {@code accountId} và đơn đang DELIVERED. */
    boolean hasDelivered(UUID accountId, UUID orderLineId);

    /** Như {@link #hasDelivered}, kèm bookId để review không phải tin bookId từ client. */
    Optional<PurchasedLine> findDeliveredLine(UUID accountId, UUID orderLineId);
}
