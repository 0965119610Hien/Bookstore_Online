package com.bookstore.payment.domain;

import java.util.Optional;
import java.util.UUID;

public interface CashPaymentRepository {

    CashPaymentId nextId();

    Optional<CashPayment> findById(CashPaymentId id);

    /** Mỗi đơn có tối đa một khoản thu ({@code order_id} unique). */
    Optional<CashPayment> findByOrderId(UUID orderId);

    /** Sau khi lưu, đối tượng đang giữ có version cũ: cần sửa tiếp thì đọc lại. */
    void save(CashPayment payment);
}
