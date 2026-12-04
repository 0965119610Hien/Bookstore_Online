package com.bookstore.delivery.application.query;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/** Truy vấn đọc cho màn hình shipper, cài đặt bằng JPQL ở infrastructure (không dựng aggregate). */
public interface DeliveryQueries {

    /**
     * Chuyến giao của một shipper.
     *
     * @param status null = mọi trạng thái; ngược lại là tên trạng thái hợp lệ
     */
    Page<DeliverySummaryView> findForShipper(UUID shipperId, String status, Pageable pageable);

    /** Rỗng nếu không có hoặc không phải của shipper này. {@code actions} để rỗng, service điền. */
    Optional<DeliveryDetailView> findDetailForShipper(UUID deliveryId, UUID shipperId);
}
