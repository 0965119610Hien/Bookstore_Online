package com.bookstore.payment;

import java.time.Instant;
import java.util.List;

/** Số liệu tiền mặt chỉ đọc cho dashboard. Chủ: payment (Dev 4). Khoảng thời gian là [from, to). */
public interface CashStatsPort {

    /** Tiền shipper đã thu nhưng chưa nộp về (khoản COLLECTED). */
    CashTotal outstanding();

    /** Như {@link #outstanding()}, theo shipper, nhiều tiền nhất trước, tối đa {@code limit} dòng. */
    List<ShipperCash> outstandingByShipper(int limit);

    /** Tiền đã nộp về cửa hàng trong [from, to), theo thời điểm xác nhận ({@code remitted_at}). */
    CashTotal remitted(Instant from, Instant to);
}
