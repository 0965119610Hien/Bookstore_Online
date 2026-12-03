package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** SHIPPING → DELIVERED (shipper giao xong). Nghe: payment (khoản thu → COLLECTED, collectedBy = shipperId). */
public record OrderDelivered(UUID orderId, String orderNo, UUID shipperId, long codAmount, Instant occurredAt) implements DomainEvent {
}
