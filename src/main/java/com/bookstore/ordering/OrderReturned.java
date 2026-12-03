package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** SHIPPING → RETURNED (khách không hài lòng, shipper ghi lý do). Kho đã nhập lại. Nghe: payment (→ VOIDED). */
public record OrderReturned(UUID orderId, String orderNo, UUID shipperId, String reason, Instant occurredAt) implements DomainEvent {
}
