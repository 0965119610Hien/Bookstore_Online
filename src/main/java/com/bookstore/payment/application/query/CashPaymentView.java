package com.bookstore.payment.application.query;

import java.time.Instant;
import java.util.UUID;

/**
 * Một khoản thu COD cho trang NVBH/Admin.
 *
 * @param collectedBy shipper đã thu (null khi chưa thu)
 * @param remittedTo  NVBH/Admin đã xác nhận nhận tiền (null khi chưa nộp)
 */
public record CashPaymentView(UUID id, UUID orderId, String orderNo, long amount, String method, String status,
                              UUID collectedBy, Instant collectedAt, UUID remittedTo, Instant remittedAt,
                              Instant voidedAt, Instant createdAt) {
}
