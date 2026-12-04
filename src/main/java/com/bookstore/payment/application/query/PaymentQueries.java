package com.bookstore.payment.application.query;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Đọc khoản thu cho màn hình, không dựng aggregate. Tham số null nghĩa là không lọc theo điều kiện đó. */
public interface PaymentQueries {

    /**
     * @param status    tên {@code CashStatus} đã kiểm tra, hoặc null
     * @param shipperId shipper đã thu ({@code collected_by}), hoặc null
     * @param orderNo   một phần mã đơn (không phân biệt hoa thường), hoặc null
     */
    Page<CashPaymentView> findForStaff(String status, UUID shipperId, String orderNo, Pageable pageable);

    Optional<CashPaymentView> findById(UUID paymentId);

    /** Tiền đang ở chỗ shipper (COLLECTED), gom theo shipper, nhiều tiền nhất trước. */
    List<ShipperCashView> outstandingByShipper();
}
