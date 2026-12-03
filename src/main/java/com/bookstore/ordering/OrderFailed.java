package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** SHIPPING → FAILED (NVBH quyết định, có lý do). Kho đã nhập lại. Nghe: delivery (→ FAILED), payment (→ VOIDED). */
public record OrderFailed(UUID orderId, String orderNo, String reason, Instant occurredAt) implements DomainEvent {
}
