package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** CONFIRMED → SHIPPING (shipper nhận hàng, qua OrderFulfillmentPort). Kho đã chốt xuất trong cùng giao dịch. */
public record OrderShipping(UUID orderId, String orderNo, UUID shipperId, Instant occurredAt) implements DomainEvent {
}
