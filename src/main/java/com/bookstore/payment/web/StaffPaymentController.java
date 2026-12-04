package com.bookstore.payment.web;

import com.bookstore.payment.application.CashRemittanceService;
import com.bookstore.payment.application.RemittanceResult;
import com.bookstore.payment.application.query.CashPaymentView;
import com.bookstore.payment.application.query.PaymentQueryService;
import com.bookstore.payment.application.query.ShipperCashView;
import com.bookstore.payment.web.dto.RemitBatchRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Khoản thu COD cho NVBH/Admin: xem tiền shipper đang giữ và xác nhận đã nhận tiền nộp về. */
@RestController
@PreAuthorize("hasRole('SALES_STAFF') or hasRole('ADMIN')")
class StaffPaymentController {
    private final CashRemittanceService remittance;
    private final PaymentQueryService queries;

    StaffPaymentController(CashRemittanceService remittance, PaymentQueryService queries) {
        this.remittance = remittance;
        this.queries = queries;
    }

    /**
     * @param status    PENDING, COLLECTED, REMITTED, VOIDED; bỏ trống = tất cả
     * @param shipperId shipper đã thu tiền
     * @param q         một phần mã đơn
     */
    @GetMapping("/api/staff/payments")
    PagedModel<CashPaymentView> list(@RequestParam(required = false) String status,
                                     @RequestParam(required = false) UUID shipperId,
                                     @RequestParam(required = false) String q,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(queries.list(status, shipperId, q, PaymentPages.newestFirst(page, size)));
    }

    /** Tiền đang ở chỗ từng shipper (COLLECTED), nhiều tiền nhất trước. */
    @GetMapping("/api/staff/payments/outstanding")
    List<ShipperCashView> outstanding() {
        return queries.outstandingByShipper();
    }

    @GetMapping("/api/staff/payments/{paymentId}")
    CashPaymentView detail(@PathVariable UUID paymentId) {
        return queries.get(paymentId);
    }

    /** Xác nhận đã nhận tiền của một khoản: COLLECTED → REMITTED. */
    @PostMapping("/api/staff/payments/{paymentId}/remit")
    CashPaymentView remit(@PathVariable UUID paymentId) {
        remittance.remit(paymentId, CurrentUser.get().id());
        return queries.get(paymentId);
    }

    /** Xác nhận nhiều khoản cùng lúc; tất cả hoặc không. */
    @PostMapping("/api/staff/payments/remit")
    RemittanceResult remitBatch(@Valid @RequestBody RemitBatchRequest request) {
        return remittance.remitBatch(request.paymentIds(), CurrentUser.get().id());
    }
}
