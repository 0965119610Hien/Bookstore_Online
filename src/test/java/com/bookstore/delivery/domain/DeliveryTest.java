package com.bookstore.delivery.domain;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeliveryTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");
    static final Instant T1 = T0.plusSeconds(600);
    static final Instant T2 = T0.plusSeconds(3600);

    final UUID shipper = UUID.randomUUID();
    final UUID otherShipper = UUID.randomUUID();
    final UUID orderId = UUID.randomUUID();

    Delivery newDelivery() {
        return Delivery.assign(DeliveryId.newId(), orderId, "DH261204000001", shipper, "Nguyễn Văn A", "0905123456",
                "12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng", 260_000, T0);
    }

    static String codeOf(Throwable e) {
        return ((DomainException) e).code();
    }

    // ---------------------------------------------------------------- tạo mới

    @Test
    void assign_creates_awaiting_pickup_with_order_snapshot() {
        var d = newDelivery();
        assertThat(d.status()).isEqualTo(DeliveryStatus.AWAITING_PICKUP);
        assertThat(d.orderId()).isEqualTo(orderId);
        assertThat(d.orderNo()).isEqualTo("DH261204000001");
        assertThat(d.shipperId()).isEqualTo(shipper);
        assertThat(d.codAmount()).isEqualTo(260_000);
        assertThat(d.assignedAt()).isEqualTo(T0);
        assertThat(d.pickedUpAt()).isNull();
        assertThat(d.deliveredAt()).isNull();
        assertThat(d.closedAt()).isNull();
        assertThat(d.reason()).isNull();
        assertThat(d.version()).isNull();
        assertThat(d.isAssignedTo(shipper)).isTrue();
        assertThat(d.isAssignedTo(otherShipper)).isFalse();
    }

    @Test
    void assign_rejects_missing_data_or_negative_cod() {
        assertThatThrownBy(() -> Delivery.assign(DeliveryId.newId(), orderId, "DH1", null, "A", "09", "HN", 1, T0))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID"));
        assertThatThrownBy(() -> Delivery.assign(DeliveryId.newId(), orderId, " ", shipper, "A", "09", "HN", 1, T0))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID"));
        assertThatThrownBy(() -> Delivery.assign(DeliveryId.newId(), orderId, "DH1", shipper, "A", "09", "", 1, T0))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID"));
        assertThatThrownBy(() -> Delivery.assign(DeliveryId.newId(), orderId, "DH1", shipper, "A", "09", "HN", -1, T0))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID"));
    }

    // ---------------------------------------------------------------- shipper

    @Test
    void happy_path_pick_up_then_complete() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThat(d.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
        assertThat(d.pickedUpAt()).isEqualTo(T1);

        d.complete(shipper, T2);
        assertThat(d.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(d.deliveredAt()).isEqualTo(T2);
        assertThat(d.closedAt()).isNull();
    }

    @Test
    void other_shipper_gets_not_found_and_nothing_changes() {
        var d = newDelivery();
        assertThatThrownBy(() -> d.pickUp(otherShipper, T1))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThatThrownBy(() -> d.pickUp(null, T1))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThat(d.status()).isEqualTo(DeliveryStatus.AWAITING_PICKUP);

        d.pickUp(shipper, T1);
        assertThatThrownBy(() -> d.complete(otherShipper, T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThatThrownBy(() -> d.returnByCustomer(otherShipper, "Sách rách", T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThat(d.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
    }

    @Test
    void cannot_complete_or_return_before_pick_up() {
        var d = newDelivery();
        assertThatThrownBy(() -> d.complete(shipper, T1))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
        assertThatThrownBy(() -> d.returnByCustomer(shipper, "Không ưng", T1))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
    }

    @Test
    void cannot_pick_up_twice() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThatThrownBy(() -> d.pickUp(shipper, T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
        assertThat(d.pickedUpAt()).isEqualTo(T1);
    }

    @Test
    void return_by_customer_stores_trimmed_reason_and_closes() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        d.returnByCustomer(shipper, "  Sách bị rách bìa  ", T2);
        assertThat(d.status()).isEqualTo(DeliveryStatus.RETURNED);
        assertThat(d.reason()).isEqualTo("Sách bị rách bìa");
        assertThat(d.closedAt()).isEqualTo(T2);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void return_requires_reason(String reason) {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThatThrownBy(() -> d.returnByCustomer(shipper, reason, T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_REASON_REQUIRED"));
        assertThat(d.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
        assertThat(d.reason()).isNull();
    }

    @Test
    void return_reason_is_limited_to_500_chars() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThatThrownBy(() -> d.returnByCustomer(shipper, "x".repeat(501), T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_REASON_TOO_LONG"));
        d.returnByCustomer(shipper, "x".repeat(500), T2);
        assertThat(d.reason()).hasSize(500);
    }

    // ---------------------------------------------------------------- theo sự kiện của ordering

    @Test
    void cancel_closes_awaiting_delivery_and_is_idempotent() {
        var d = newDelivery();
        assertThat(d.cancel(" Khách gọi điện hủy ", T1)).isTrue();
        assertThat(d.status()).isEqualTo(DeliveryStatus.CANCELLED);
        assertThat(d.reason()).isEqualTo("Khách gọi điện hủy");
        assertThat(d.closedAt()).isEqualTo(T1);

        assertThat(d.cancel("lần hai", T2)).isFalse();
        assertThat(d.reason()).isEqualTo("Khách gọi điện hủy");
        assertThat(d.closedAt()).isEqualTo(T1);
    }

    @Test
    void cancel_after_pick_up_is_rejected() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThatThrownBy(() -> d.cancel("Hủy", T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
        assertThat(d.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
    }

    @Test
    void fail_closes_in_transit_delivery_and_is_idempotent() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        assertThat(d.fail("Không liên lạc được người nhận", T2)).isTrue();
        assertThat(d.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(d.reason()).isEqualTo("Không liên lạc được người nhận");
        assertThat(d.closedAt()).isEqualTo(T2);
        assertThat(d.fail("lần hai", T2.plusSeconds(1))).isFalse();
        assertThat(d.closedAt()).isEqualTo(T2);
    }

    @Test
    void fail_before_pick_up_is_rejected() {
        var d = newDelivery();
        assertThatThrownBy(() -> d.fail("Thất bại", T1))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
    }

    @Test
    void reason_from_event_is_normalized_not_validated() {
        var d = newDelivery();
        assertThat(d.cancel("  ", T1)).isTrue();
        assertThat(d.reason()).isNull();

        var long1 = newDelivery();
        long1.cancel("y".repeat(600), T1);
        assertThat(long1.reason()).hasSize(Delivery.REASON_MAX_LENGTH);
    }

    @Test
    void terminal_delivery_cannot_be_changed_by_shipper() {
        var d = newDelivery();
        d.pickUp(shipper, T1);
        d.complete(shipper, T2);
        assertThatThrownBy(() -> d.returnByCustomer(shipper, "Muộn", T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
        assertThatThrownBy(() -> d.fail("Muộn", T2))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
    }
}
