package com.bookstore.payment.domain;

import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Khoản thu COD của một đơn đã xác nhận. Mở khi payment nghe {@code OrderConfirmed} (PENDING, số tiền = tổng đơn);
 * shipper giao xong thì COLLECTED (shipper đang giữ tiền); NVBH/Admin xác nhận đã nhận tiền nộp về thì REMITTED.
 * Đơn bị hủy sau xác nhận, khách trả hoặc giao thất bại thì VOIDED (không có tiền nào được thu).
 */
public class CashPayment extends AggregateRoot {
    private final CashPaymentId id;
    private final UUID orderId;
    private final String orderNo;
    private final long amount;
    private final PaymentMethodType method;
    private CashStatus status;
    private UUID collectedBy;
    private Instant collectedAt;
    private UUID remittedTo;
    private Instant remittedAt;
    private Instant voidedAt;
    private final Instant createdAt;
    private final Integer version;

    private CashPayment(CashPaymentId id, UUID orderId, String orderNo, long amount, PaymentMethodType method,
                        CashStatus status, UUID collectedBy, Instant collectedAt, UUID remittedTo, Instant remittedAt,
                        Instant voidedAt, Instant createdAt, Integer version) {
        this.id = id;
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.amount = amount;
        this.method = method;
        this.status = status;
        this.collectedBy = collectedBy;
        this.collectedAt = collectedAt;
        this.remittedTo = remittedTo;
        this.remittedAt = remittedAt;
        this.voidedAt = voidedAt;
        this.createdAt = createdAt;
        this.version = version;
    }

    /** Mở khoản thu PENDING cho đơn vừa được xác nhận. */
    public static CashPayment open(CashPaymentId id, UUID orderId, String orderNo, long amount,
                                   PaymentMethodType method, Instant now) {
        if (id == null || orderId == null || method == null || now == null
                || orderNo == null || orderNo.isBlank()) {
            throw new DomainException("PAYMENT_INVALID", "Thiếu thông tin để tạo khoản thu");
        }
        if (amount < 0) {
            throw new DomainException("PAYMENT_INVALID", "Số tiền thu không hợp lệ");
        }
        return new CashPayment(id, orderId, orderNo, amount, method, CashStatus.PENDING, null, null, null, null,
                null, now, null);
    }

    /** Chỉ dùng trong mapper: dựng lại từ DB, không kiểm tra. */
    public static CashPayment restore(CashPaymentId id, UUID orderId, String orderNo, long amount,
                                      PaymentMethodType method, CashStatus status, UUID collectedBy,
                                      Instant collectedAt, UUID remittedTo, Instant remittedAt, Instant voidedAt,
                                      Instant createdAt, Integer version) {
        return new CashPayment(id, orderId, orderNo, amount, method, status, collectedBy, collectedAt, remittedTo,
                remittedAt, voidedAt, createdAt, version);
    }

    /**
     * Shipper giao xong và đã thu tiền: PENDING → COLLECTED.
     *
     * @param collected số tiền shipper thu theo đơn; phải khớp số tiền của khoản thu
     * @return false nếu chính shipper này đã thu từ trước (sự kiện được phát lại), không đổi gì
     */
    public boolean collect(UUID shipperId, long collected, Instant now) {
        if (shipperId == null) {
            throw new DomainException("PAYMENT_INVALID", "Thiếu shipper thu tiền");
        }
        if ((status == CashStatus.COLLECTED || status == CashStatus.REMITTED) && shipperId.equals(collectedBy)) {
            return false;
        }
        var target = status.transitionTo(CashStatus.COLLECTED);
        if (collected != amount) {
            throw new DomainException("PAYMENT_AMOUNT_MISMATCH",
                    "Số tiền thu " + collected + " không khớp số tiền cần thu " + amount + " của đơn " + orderNo);
        }
        status = target;
        collectedBy = shipperId;
        collectedAt = now;
        return true;
    }

    /** NVBH/Admin xác nhận đã nhận tiền shipper nộp về: COLLECTED → REMITTED. */
    public void remit(UUID staffId, Instant now) {
        if (staffId == null) {
            throw new DomainException("PAYMENT_INVALID", "Thiếu người xác nhận nhận tiền");
        }
        status = status.transitionTo(CashStatus.REMITTED);
        remittedTo = staffId;
        remittedAt = now;
    }

    /**
     * Không thu tiền nữa (đơn hủy sau xác nhận, khách trả, giao thất bại): PENDING → VOIDED.
     *
     * @return false nếu đã VOIDED từ trước (sự kiện được phát lại), không đổi gì
     */
    public boolean voidPayment(Instant now) {
        if (status == CashStatus.VOIDED) {
            return false;
        }
        status = status.transitionTo(CashStatus.VOIDED);
        voidedAt = now;
        return true;
    }

    public CashPaymentId id() { return id; }
    public UUID orderId() { return orderId; }
    public String orderNo() { return orderNo; }
    public long amount() { return amount; }
    public PaymentMethodType method() { return method; }
    public CashStatus status() { return status; }
    public UUID collectedBy() { return collectedBy; }
    public Instant collectedAt() { return collectedAt; }
    public UUID remittedTo() { return remittedTo; }
    public Instant remittedAt() { return remittedAt; }
    public Instant voidedAt() { return voidedAt; }
    public Instant createdAt() { return createdAt; }
    public Integer version() { return version; }

    @Override
    public boolean equals(Object o) {
        return o instanceof CashPayment other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
