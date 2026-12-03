package com.bookstore.ordering;

import java.util.UUID;

/**
 * Cổng cho delivery (Dev 4) báo tiến trình giao hàng. Chủ: ordering (Dev 3).
 * <p>
 * Thay cho các sự kiện DeliveryStarted/Completed/Returned: delivery đã phụ thuộc ordering
 * (nghe {@link OrderConfirmed}), nên nếu ordering nghe ngược sự kiện của delivery sẽ thành
 * vòng phụ thuộc mà Spring Modulith chặn. Gọi trong giao dịch của delivery: đơn, chuyến giao
 * và tồn kho cùng commit hoặc cùng rollback.
 * <p>
 * Ném {@code DomainException} nếu chuyển trạng thái không hợp lệ (ví dụ đơn đã bị NVBH hủy),
 * khi đó delivery nên để giao dịch rollback và báo lỗi cho shipper.
 */
public interface OrderFulfillmentPort {

    /** Shipper nhận hàng đi giao: CONFIRMED → SHIPPING, chốt xuất kho. */
    void markShipping(UUID orderId, UUID shipperId);

    /** Giao thành công, đã thu tiền: SHIPPING → DELIVERED. */
    void markDelivered(UUID orderId, UUID shipperId);

    /** Khách không hài lòng, trả hàng: SHIPPING → RETURNED, nhập lại kho. {@code reason} bắt buộc. */
    void markReturned(UUID orderId, UUID shipperId, String reason);
}
