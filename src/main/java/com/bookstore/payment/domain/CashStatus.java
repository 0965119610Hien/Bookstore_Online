package com.bookstore.payment.domain;

import com.bookstore.shared.domain.DomainException;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Vòng đời khoản thu tiền mặt (State pattern).
 * <pre>
 * PENDING   → COLLECTED (đơn giao xong, shipper đã thu) | VOIDED (đơn hủy sau xác nhận / khách trả / giao thất bại)
 * COLLECTED → REMITTED  (NVBH/Admin xác nhận đã nhận tiền shipper nộp về)
 * </pre>
 * REMITTED, VOIDED là trạng thái cuối.
 */
public enum CashStatus {
    PENDING("Chưa thu"),
    COLLECTED("Shipper đang giữ"),
    REMITTED("Đã nộp về"),
    VOIDED("Đã hủy");

    private static final Map<CashStatus, Set<CashStatus>> NEXT = Map.of(
            PENDING, EnumSet.of(COLLECTED, VOIDED),
            COLLECTED, EnumSet.of(REMITTED));

    private final String label;

    CashStatus(String label) {
        this.label = label;
    }

    /** Nhãn tiếng Việt (khớp CASH_STATUS ở frontend) để đưa vào thông báo lỗi. */
    public String label() {
        return label;
    }

    public boolean canMoveTo(CashStatus target) {
        return NEXT.getOrDefault(this, Set.of()).contains(target);
    }

    /** Trả về {@code target} nếu hợp lệ, ngược lại ném {@code PAYMENT_INVALID_TRANSITION}. */
    public CashStatus transitionTo(CashStatus target) {
        if (!canMoveTo(target)) {
            throw new DomainException("PAYMENT_INVALID_TRANSITION",
                    "Khoản thu đang ở trạng thái \"" + label + "\", không thể chuyển sang \"" + target.label + "\"");
        }
        return target;
    }

    public boolean isTerminal() {
        return !NEXT.containsKey(this);
    }
}
