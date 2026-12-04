package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** PENDING → REJECTED (NVBH, có lý do). Kho đã được nhả trong cùng giao dịch. Nghe: chưa có (để thông báo, thống kê). */
public record OrderRejected(UUID orderId, String orderNo, String reason, Instant occurredAt) implements DomainEvent {
}
