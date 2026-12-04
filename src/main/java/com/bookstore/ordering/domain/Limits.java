package com.bookstore.ordering.domain;

import com.bookstore.shared.domain.DomainException;

/** Giới hạn nghiệp vụ dùng chung trong module ordering. */
public final class Limits {
    /** Số cuốn tối đa của một đầu sách trong giỏ và trong một đơn. */
    public static final int MAX_QUANTITY_PER_BOOK = 10;
    public static final int REASON_MAX_LENGTH = 500;
    public static final int NOTE_MAX_LENGTH = 500;

    private Limits() {
    }

    /** Lý do bắt buộc (từ chối, hủy, trả, thất bại): không rỗng, tối đa 500 ký tự. Trả về bản đã trim. */
    public static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("ORDER_REASON_REQUIRED", "Vui lòng nhập lý do");
        }
        var trimmed = reason.strip();
        if (trimmed.length() > REASON_MAX_LENGTH) {
            throw new DomainException("ORDER_REASON_TOO_LONG", "Lý do tối đa " + REASON_MAX_LENGTH + " ký tự");
        }
        return trimmed;
    }

    /** Ghi chú tùy chọn: rỗng thành null, tối đa 500 ký tự. */
    public static String optionalNote(String note) {
        if (note == null || note.isBlank()) return null;
        var trimmed = note.strip();
        if (trimmed.length() > NOTE_MAX_LENGTH) {
            throw new DomainException("ORDER_NOTE_TOO_LONG", "Ghi chú tối đa " + NOTE_MAX_LENGTH + " ký tự");
        }
        return trimmed;
    }
}
