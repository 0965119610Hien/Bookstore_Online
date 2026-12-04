package com.bookstore.delivery.domain;

import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Chuyến giao COD của một đơn đã xác nhận. Tạo khi delivery nghe {@code OrderConfirmed}; shipper được chọn
 * nhận hàng, giao xong hoặc ghi nhận khách trả; NVBH hủy đơn / đánh dấu thất bại thì chuyến giao đóng theo.
 * <p>
 * Chỉ shipper được giao mới thao tác được. Sai shipper ném {@code DELIVERY_NOT_FOUND} để không lộ sự tồn tại
 * của chuyến giao người khác.
 */
public class Delivery extends AggregateRoot {
    public static final int REASON_MAX_LENGTH = 500;

    private final DeliveryId id;
    private final UUID orderId;
    private final String orderNo;
    private final UUID shipperId;
    private DeliveryStatus status;
    private final String receiverName;
    private final String receiverPhone;
    private final String address;
    private final long codAmount;
    private String reason;
    private final Instant assignedAt;
    private Instant pickedUpAt;
    private Instant deliveredAt;
    private Instant closedAt;
    private final Integer version;

    private Delivery(DeliveryId id, UUID orderId, String orderNo, UUID shipperId, DeliveryStatus status,
                     String receiverName, String receiverPhone, String address, long codAmount, String reason,
                     Instant assignedAt, Instant pickedUpAt, Instant deliveredAt, Instant closedAt, Integer version) {
        this.id = id;
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.shipperId = shipperId;
        this.status = status;
        this.receiverName = receiverName;
        this.receiverPhone = receiverPhone;
        this.address = address;
        this.codAmount = codAmount;
        this.reason = reason;
        this.assignedAt = assignedAt;
        this.pickedUpAt = pickedUpAt;
        this.deliveredAt = deliveredAt;
        this.closedAt = closedAt;
        this.version = version;
    }

    /** Tạo chuyến giao mới cho đơn vừa được xác nhận, trạng thái AWAITING_PICKUP. */
    public static Delivery assign(DeliveryId id, UUID orderId, String orderNo, UUID shipperId, String receiverName,
                                  String receiverPhone, String address, long codAmount, Instant now) {
        if (id == null || orderId == null || shipperId == null || now == null
                || isBlank(orderNo) || isBlank(receiverName) || isBlank(receiverPhone) || isBlank(address)) {
            throw new DomainException("DELIVERY_INVALID", "Thiếu thông tin để tạo chuyến giao");
        }
        if (codAmount < 0) {
            throw new DomainException("DELIVERY_INVALID", "Số tiền thu hộ không hợp lệ");
        }
        return new Delivery(id, orderId, orderNo, shipperId, DeliveryStatus.AWAITING_PICKUP, receiverName,
                receiverPhone, address, codAmount, null, now, null, null, null, null);
    }

    /** Chỉ dùng trong mapper: dựng lại từ DB, không kiểm tra. */
    public static Delivery restore(DeliveryId id, UUID orderId, String orderNo, UUID shipperId, DeliveryStatus status,
                                   String receiverName, String receiverPhone, String address, long codAmount,
                                   String reason, Instant assignedAt, Instant pickedUpAt, Instant deliveredAt,
                                   Instant closedAt, Integer version) {
        return new Delivery(id, orderId, orderNo, shipperId, status, receiverName, receiverPhone, address, codAmount,
                reason, assignedAt, pickedUpAt, deliveredAt, closedAt, version);
    }

    // ---------------------------------------------------------------- Shipper

    /** Shipper nhận hàng đi giao: AWAITING_PICKUP → IN_TRANSIT. */
    public void pickUp(UUID shipperId, Instant now) {
        requireAssignedTo(shipperId);
        status = status.transitionTo(DeliveryStatus.IN_TRANSIT);
        pickedUpAt = now;
    }

    /** Giao thành công, đã thu tiền: IN_TRANSIT → DELIVERED. */
    public void complete(UUID shipperId, Instant now) {
        requireAssignedTo(shipperId);
        status = status.transitionTo(DeliveryStatus.DELIVERED);
        deliveredAt = now;
    }

    /** Khách không hài lòng, trả hàng: IN_TRANSIT → RETURNED, bắt buộc lý do. */
    public void returnByCustomer(UUID shipperId, String reason, Instant now) {
        requireAssignedTo(shipperId);
        var target = status.transitionTo(DeliveryStatus.RETURNED);
        var why = requireReason(reason);
        status = target;
        this.reason = why;
        closedAt = now;
    }

    // ---------------------------------------------------------------- Theo sự kiện của ordering

    /**
     * NVBH hủy đơn đã xác nhận: AWAITING_PICKUP → CANCELLED.
     *
     * @return false nếu đã CANCELLED từ trước (sự kiện được phát lại), không đổi gì
     */
    public boolean cancel(String reason, Instant now) {
        if (status == DeliveryStatus.CANCELLED) {
            return false;
        }
        status = status.transitionTo(DeliveryStatus.CANCELLED);
        this.reason = normalizeReason(reason);
        closedAt = now;
        return true;
    }

    /**
     * NVBH đánh dấu giao thất bại: IN_TRANSIT → FAILED.
     *
     * @return false nếu đã FAILED từ trước (sự kiện được phát lại), không đổi gì
     */
    public boolean fail(String reason, Instant now) {
        if (status == DeliveryStatus.FAILED) {
            return false;
        }
        status = status.transitionTo(DeliveryStatus.FAILED);
        this.reason = normalizeReason(reason);
        closedAt = now;
        return true;
    }

    // ---------------------------------------------------------------- nội bộ

    public boolean isAssignedTo(UUID shipperId) {
        return this.shipperId.equals(shipperId);
    }

    private void requireAssignedTo(UUID shipperId) {
        if (shipperId == null || !isAssignedTo(shipperId)) {
            throw new DomainException("DELIVERY_NOT_FOUND", "Không tìm thấy chuyến giao");
        }
    }

    private static String requireReason(String reason) {
        if (isBlank(reason)) {
            throw new DomainException("DELIVERY_REASON_REQUIRED", "Vui lòng nhập lý do khách trả hàng");
        }
        var trimmed = reason.strip();
        if (trimmed.length() > REASON_MAX_LENGTH) {
            throw new DomainException("DELIVERY_REASON_TOO_LONG", "Lý do tối đa " + REASON_MAX_LENGTH + " ký tự");
        }
        return trimmed;
    }

    /** Lý do đến từ ordering (đã kiểm tra ở đó): chỉ chuẩn hóa, không ném lỗi để listener không kẹt. */
    private static String normalizeReason(String reason) {
        if (isBlank(reason)) {
            return null;
        }
        var trimmed = reason.strip();
        return trimmed.length() > REASON_MAX_LENGTH ? trimmed.substring(0, REASON_MAX_LENGTH) : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // ---------------------------------------------------------------- getter

    public DeliveryId id() { return id; }
    public UUID orderId() { return orderId; }
    public String orderNo() { return orderNo; }
    public UUID shipperId() { return shipperId; }
    public DeliveryStatus status() { return status; }
    public String receiverName() { return receiverName; }
    public String receiverPhone() { return receiverPhone; }
    public String address() { return address; }
    public long codAmount() { return codAmount; }
    public String reason() { return reason; }
    public Instant assignedAt() { return assignedAt; }
    public Instant pickedUpAt() { return pickedUpAt; }
    public Instant deliveredAt() { return deliveredAt; }
    public Instant closedAt() { return closedAt; }
    public Integer version() { return version; }

    @Override
    public boolean equals(Object o) {
        return o instanceof Delivery other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
