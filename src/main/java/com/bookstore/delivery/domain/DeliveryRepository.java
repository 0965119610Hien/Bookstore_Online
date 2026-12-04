package com.bookstore.delivery.domain;

import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository {

    DeliveryId nextId();

    Optional<Delivery> findById(DeliveryId id);

    /** Mỗi đơn có tối đa một chuyến giao ({@code order_id} unique). */
    Optional<Delivery> findByOrderId(UUID orderId);

    /** Sau khi lưu, đối tượng đang giữ có version cũ: cần sửa tiếp thì đọc lại. */
    void save(Delivery delivery);
}
