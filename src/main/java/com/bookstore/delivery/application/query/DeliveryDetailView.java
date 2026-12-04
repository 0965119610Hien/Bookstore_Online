package com.bookstore.delivery.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Chi tiết chuyến giao cho shipper.
 *
 * @param reason  lý do khách trả, hoặc lý do NVBH hủy/đánh dấu thất bại
 * @param actions thao tác shipper làm được lúc này: PICK_UP (chờ lấy hàng); DELIVER, RETURN (đang giao)
 */
public record DeliveryDetailView(UUID id, UUID orderId, String orderNo, String status, String receiverName,
                                 String receiverPhone, String address, long codAmount, String reason,
                                 Instant assignedAt, Instant pickedUpAt, Instant deliveredAt, Instant closedAt,
                                 List<String> actions) {

    public DeliveryDetailView withActions(List<String> actions) {
        return new DeliveryDetailView(id, orderId, orderNo, status, receiverName, receiverPhone, address, codAmount,
                reason, assignedAt, pickedUpAt, deliveredAt, closedAt, List.copyOf(actions));
    }
}
