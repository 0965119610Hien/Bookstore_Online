package com.bookstore.ordering.application.query;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/** Truy vấn đọc cho màn hình, cài đặt bằng JPQL ở infrastructure (không dựng aggregate). */
public interface OrderQueries {

    Page<OrderSummaryView> findByCustomer(UUID customerId, Pageable pageable);

    /**
     * @param status  null = mọi trạng thái
     * @param keyword null = không lọc; khớp một phần mã đơn hoặc SĐT người nhận
     */
    Page<OrderSummaryView> search(String status, String keyword, Pageable pageable);

    /** {@code actions} để rỗng, service điền theo người xem. */
    Optional<OrderDetailView> findDetail(UUID orderId);
}
