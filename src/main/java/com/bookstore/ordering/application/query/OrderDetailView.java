package com.bookstore.ordering.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Chi tiết đơn (cũng là hóa đơn).
 *
 * @param actions thao tác người xem được làm lúc này: CANCEL (khách); CONFIRM, REJECT, CANCEL, FAIL (NVBH)
 */
public record OrderDetailView(UUID id, String orderNo, UUID customerId, String status, String paymentMethod,
                              String receiverName, String receiverPhone, String shippingAddress,
                              long subtotal, long shippingFee, long total, String note, String reason,
                              UUID handledBy, UUID shipperId, Instant placedAt, Instant confirmedAt,
                              Instant deliveredAt, List<Line> lines, List<StatusChangeView> history,
                              List<String> actions) {

    public record Line(UUID id, UUID bookId, String title, long unitPrice, int quantity, long lineTotal) {
    }

    /** @param fromStatus null cho lần tạo đơn */
    public record StatusChangeView(String fromStatus, String toStatus, String actorRole, String reason,
                                   Instant createdAt) {
    }

    public OrderDetailView withActions(List<String> actions) {
        return new OrderDetailView(id, orderNo, customerId, status, paymentMethod, receiverName, receiverPhone,
                shippingAddress, subtotal, shippingFee, total, note, reason, handledBy, shipperId, placedAt,
                confirmedAt, deliveredAt, lines, history, List.copyOf(actions));
    }
}
