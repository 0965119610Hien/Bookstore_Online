package com.bookstore.payment.application.query;

import com.bookstore.payment.domain.CashStatus;
import com.bookstore.shared.domain.DomainException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Đọc khoản thu cho NVBH/Admin: kiểm tra và chuẩn hóa bộ lọc trước khi truy vấn. */
@Service
@Transactional(readOnly = true)
public class PaymentQueryService {
    static final int ORDER_NO_MAX_LENGTH = 20;

    private final PaymentQueries queries;

    public PaymentQueryService(PaymentQueries queries) {
        this.queries = queries;
    }

    /**
     * @param status  PENDING, COLLECTED, REMITTED, VOIDED; bỏ trống = tất cả
     * @param orderNo một phần mã đơn; bỏ trống = không lọc
     */
    public Page<CashPaymentView> list(String status, UUID shipperId, String orderNo, Pageable pageable) {
        return queries.findForStaff(parseStatus(status), shipperId, normalizeOrderNo(orderNo), pageable);
    }

    public CashPaymentView get(UUID paymentId) {
        return queries.findById(paymentId)
                .orElseThrow(() -> new DomainException("PAYMENT_NOT_FOUND", "Không tìm thấy khoản thu"));
    }

    public List<ShipperCashView> outstandingByShipper() {
        return queries.outstandingByShipper();
    }

    private static String parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return CashStatus.valueOf(status.strip().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException ex) {
            throw new DomainException("PAYMENT_STATUS_INVALID", "Trạng thái khoản thu không hợp lệ: " + status);
        }
    }

    private static String normalizeOrderNo(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return null;
        }
        var trimmed = orderNo.strip().toUpperCase(Locale.ROOT);
        return trimmed.length() > ORDER_NO_MAX_LENGTH ? trimmed.substring(0, ORDER_NO_MAX_LENGTH) : trimmed;
    }
}
