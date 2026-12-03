package com.bookstore.ordering;

import com.bookstore.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** PENDING → CONFIRMED (NVBH chọn shipper). Nghe: delivery (tạo chuyến giao), payment (tạo khoản thu PENDING, số tiền = codAmount). */
public record OrderConfirmed(UUID orderId, String orderNo, UUID customerId, UUID shipperId,
                             String receiverName, String receiverPhone, String shippingAddress, long codAmount, Instant occurredAt) implements DomainEvent {
}
