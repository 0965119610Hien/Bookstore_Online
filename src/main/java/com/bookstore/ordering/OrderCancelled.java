package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * PENDING → CANCELLED (khách) hoặc PENDING/CONFIRMED → CANCELLED (NVBH). Kho đã được nhả.
 * Nghe: delivery (hủy chuyến giao nếu có), payment (→ VOIDED nếu có).
 *
 * @param previousStatus "PENDING" hoặc "CONFIRMED"
 */
public record OrderCancelled(UUID orderId, String orderNo, String previousStatus, String reason,
                             Instant occurredAt) implements DomainEvent {

    /** true nếu đơn đã được xác nhận trước khi hủy: lúc đó đã có Delivery và CashPayment. */
    public boolean wasConfirmed() {
        return "CONFIRMED".equals(previousStatus);
    }
}
