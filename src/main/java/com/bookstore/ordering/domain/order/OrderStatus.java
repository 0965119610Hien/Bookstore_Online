package com.bookstore.ordering.domain.order;

import com.bookstore.shared.domain.DomainException;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Vòng đời đơn hàng (State pattern): mỗi trạng thái biết nó được chuyển sang đâu.
 * <pre>
 * PENDING   → CONFIRMED | REJECTED | CANCELLED
 * CONFIRMED → SHIPPING  | CANCELLED
 * SHIPPING  → DELIVERED | RETURNED | FAILED
 * </pre>
 * REJECTED, CANCELLED, DELIVERED, RETURNED, FAILED là trạng thái cuối.
 */
public enum OrderStatus {
    PENDING, CONFIRMED, SHIPPING, DELIVERED, REJECTED, CANCELLED, RETURNED, FAILED;

    private static final Map<OrderStatus, Set<OrderStatus>> NEXT = Map.of(
            PENDING, EnumSet.of(CONFIRMED, REJECTED, CANCELLED),
            CONFIRMED, EnumSet.of(SHIPPING, CANCELLED),
            SHIPPING, EnumSet.of(DELIVERED, RETURNED, FAILED));

    public boolean canMoveTo(OrderStatus target) {
        return NEXT.getOrDefault(this, Set.of()).contains(target);
    }

    /** Trả về {@code target} nếu hợp lệ, ngược lại ném {@code ORDER_INVALID_TRANSITION}. */
    public OrderStatus transitionTo(OrderStatus target) {
        if (!canMoveTo(target)) {
            throw new DomainException("ORDER_INVALID_TRANSITION",
                    "Không thể chuyển đơn từ " + this + " sang " + target);
        }
        return target;
    }

    public boolean isTerminal() {
        return !NEXT.containsKey(this);
    }

    /** Vào trạng thái này bắt buộc có lý do. */
    public boolean requiresReason() {
        return this == REJECTED || this == CANCELLED || this == RETURNED || this == FAILED;
    }
}
