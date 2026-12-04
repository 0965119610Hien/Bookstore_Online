package com.bookstore.payment.application;

import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;
import com.bookstore.payment.domain.CashPaymentRepository;
import com.bookstore.shared.application.AuditLogger;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * NVBH/Admin xác nhận đã nhận tiền shipper nộp về: khoản thu COLLECTED → REMITTED, ghi nhật ký kiểm toán.
 * Hai người cùng xác nhận một khoản thì người sau bị từ chối (optimistic lock → 409 hoặc sai trạng thái → 422).
 */
@Service
public class CashRemittanceService {
    public static final int MAX_BATCH = 100;
    static final String AUDIT_ACTION = "CASH_REMITTED";

    private final CashPaymentRepository payments;
    private final AuditLogger audit;
    private final Clock clock;

    public CashRemittanceService(CashPaymentRepository payments, AuditLogger audit, Clock clock) {
        this.payments = payments;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public RemittanceResult remit(UUID paymentId, UUID staffId) {
        return remitBatch(List.of(paymentId), staffId);
    }

    /**
     * Xác nhận nhiều khoản cùng lúc (vd mọi khoản một shipper đang giữ). Tất cả hoặc không: một khoản không tồn tại
     * hoặc không ở trạng thái COLLECTED thì không khoản nào đổi. Id trùng được tính một lần.
     */
    @Transactional
    public RemittanceResult remitBatch(Collection<UUID> paymentIds, UUID staffId) {
        var ids = new LinkedHashSet<>(paymentIds == null ? List.<UUID>of() : paymentIds);
        if (ids.isEmpty()) {
            throw new DomainException("PAYMENT_BATCH_EMPTY", "Chưa chọn khoản thu nào");
        }
        if (ids.size() > MAX_BATCH) {
            throw new DomainException("PAYMENT_BATCH_TOO_LARGE", "Mỗi lần xác nhận tối đa " + MAX_BATCH + " khoản");
        }
        var now = clock.instant();
        var remitted = new ArrayList<CashPayment>(ids.size());
        for (var id : ids) {      // đổi trong bộ nhớ trước, chưa lưu gì: lỗi ở khoản nào thì cả lô dừng
            var payment = payments.findById(new CashPaymentId(id))
                    .orElseThrow(() -> new DomainException("PAYMENT_NOT_FOUND", "Không tìm thấy khoản thu"));
            payment.remit(staffId, now);
            remitted.add(payment);
        }
        long total = 0;
        for (var payment : remitted) {
            payments.save(payment);
            audit.log(staffId, AUDIT_ACTION, "CashPayment", payment.id().value().toString(), Map.of(
                    "orderNo", payment.orderNo(),
                    "amount", payment.amount(),
                    "collectedBy", payment.collectedBy().toString()));
            total += payment.amount();
        }
        return new RemittanceResult(remitted.size(), total);
    }
}
