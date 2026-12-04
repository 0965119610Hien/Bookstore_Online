package com.bookstore.delivery.domain;

import com.bookstore.shared.domain.DomainException;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Vòng đời chuyến giao (State pattern): mỗi trạng thái biết nó được chuyển sang đâu.
 * <pre>
 * AWAITING_PICKUP → IN_TRANSIT (shipper nhận hàng) | CANCELLED (NVBH hủy đơn đã xác nhận)
 * IN_TRANSIT      → DELIVERED (giao xong) | RETURNED (khách trả, có lý do) | FAILED (NVBH đánh dấu thất bại)
 * </pre>
 * DELIVERED, RETURNED, FAILED, CANCELLED là trạng thái cuối.
 */
public enum DeliveryStatus {
    AWAITING_PICKUP("Chờ lấy hàng"),
    IN_TRANSIT("Đang giao"),
    DELIVERED("Đã giao"),
    RETURNED("Khách trả hàng"),
    FAILED("Giao thất bại"),
    CANCELLED("Đã hủy");

    private static final Map<DeliveryStatus, Set<DeliveryStatus>> NEXT = Map.of(
            AWAITING_PICKUP, EnumSet.of(IN_TRANSIT, CANCELLED),
            IN_TRANSIT, EnumSet.of(DELIVERED, RETURNED, FAILED));

    private final String label;

    DeliveryStatus(String label) {
        this.label = label;
    }

    /** Nhãn tiếng Việt để đưa vào thông báo lỗi. */
    public String label() {
        return label;
    }

    public boolean canMoveTo(DeliveryStatus target) {
        return NEXT.getOrDefault(this, Set.of()).contains(target);
    }

    /** Trả về {@code target} nếu hợp lệ, ngược lại ném {@code DELIVERY_INVALID_TRANSITION}. */
    public DeliveryStatus transitionTo(DeliveryStatus target) {
        if (!canMoveTo(target)) {
            throw new DomainException("DELIVERY_INVALID_TRANSITION",
                    "Chuyến giao đang ở trạng thái \"" + label + "\", không thể chuyển sang \"" + target.label + "\"");
        }
        return target;
    }

    public boolean isTerminal() {
        return !NEXT.containsKey(this);
    }
}
