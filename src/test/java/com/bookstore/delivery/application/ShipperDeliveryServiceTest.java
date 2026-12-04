package com.bookstore.delivery.application;

import com.bookstore.delivery.domain.Delivery;
import com.bookstore.delivery.domain.DeliveryId;
import com.bookstore.delivery.domain.DeliveryStatus;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShipperDeliveryServiceTest {
    final DeliveryDoubles.Deliveries deliveries = new DeliveryDoubles.Deliveries();
    final DeliveryDoubles.Fulfillment fulfillment = new DeliveryDoubles.Fulfillment();
    final MutableClock clock = MutableClock.at("2026-12-04T03:00:00Z");
    final ShipperDeliveryService service = new ShipperDeliveryService(deliveries, fulfillment, clock);

    final UUID shipper = UUID.randomUUID();
    final UUID orderId = UUID.randomUUID();
    UUID deliveryId;

    @BeforeEach
    void setUp() {
        var d = Delivery.assign(DeliveryId.newId(), orderId, "DH261204000001", shipper, "Nguyễn Văn A",
                "0905123456", "12 Lê Duẩn, Đà Nẵng", 260_000, clock.instant());
        deliveries.save(d);
        deliveryId = d.id().value();
        deliveries.saves = 0;
    }

    static String codeOf(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void pick_up_moves_delivery_and_tells_ordering_with_same_shipper() {
        clock.advance(Duration.ofMinutes(10));
        service.pickUp(deliveryId, shipper);

        var saved = deliveries.get(deliveryId);
        assertThat(saved.status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
        assertThat(saved.pickedUpAt()).isEqualTo(clock.instant());
        assertThat(fulfillment.calls).containsExactly(
                new DeliveryDoubles.Fulfillment.Call("SHIPPING", orderId, shipper, null));
    }

    @Test
    void complete_marks_order_delivered() {
        service.pickUp(deliveryId, shipper);
        clock.advance(Duration.ofHours(1));
        service.complete(deliveryId, shipper);

        var saved = deliveries.get(deliveryId);
        assertThat(saved.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(saved.deliveredAt()).isEqualTo(clock.instant());
        assertThat(fulfillment.calls).extracting(DeliveryDoubles.Fulfillment.Call::action)
                .containsExactly("SHIPPING", "DELIVERED");
    }

    @Test
    void return_passes_trimmed_reason_to_ordering() {
        service.pickUp(deliveryId, shipper);
        service.returnByCustomer(deliveryId, shipper, "  Sách bị rách bìa ");

        assertThat(deliveries.get(deliveryId).status()).isEqualTo(DeliveryStatus.RETURNED);
        assertThat(fulfillment.calls.getLast())
                .isEqualTo(new DeliveryDoubles.Fulfillment.Call("RETURNED", orderId, shipper, "Sách bị rách bìa"));
    }

    @Test
    void return_without_reason_is_rejected_before_calling_ordering() {
        service.pickUp(deliveryId, shipper);
        fulfillment.calls.clear();
        deliveries.saves = 0;

        assertThatThrownBy(() -> service.returnByCustomer(deliveryId, shipper, " "))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_REASON_REQUIRED"));
        assertThat(fulfillment.calls).isEmpty();
        assertThat(deliveries.saves).isZero();
        assertThat(deliveries.get(deliveryId).status()).isEqualTo(DeliveryStatus.IN_TRANSIT);
    }

    @Test
    void other_shipper_gets_not_found_and_ordering_is_not_called() {
        var other = UUID.randomUUID();
        assertThatThrownBy(() -> service.pickUp(deliveryId, other))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThatThrownBy(() -> service.complete(deliveryId, other))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThatThrownBy(() -> service.returnByCustomer(deliveryId, other, "Không ưng"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
        assertThat(fulfillment.calls).isEmpty();
        assertThat(deliveries.saves).isZero();
    }

    @Test
    void unknown_delivery_is_not_found() {
        assertThatThrownBy(() -> service.pickUp(UUID.randomUUID(), shipper))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_NOT_FOUND"));
    }

    @Test
    void invalid_transition_does_not_call_ordering() {
        assertThatThrownBy(() -> service.complete(deliveryId, shipper))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("DELIVERY_INVALID_TRANSITION"));
        assertThat(fulfillment.calls).isEmpty();
    }

    /** Ordering từ chối (vd NVBH vừa hủy đơn): lỗi lan ra để giao dịch rollback và shipper thấy thông báo. */
    @Test
    void ordering_rejection_propagates() {
        fulfillment.failWith = new DomainException("ORDER_INVALID_TRANSITION", "Không thể chuyển đơn từ CANCELLED sang SHIPPING");
        assertThatThrownBy(() -> service.pickUp(deliveryId, shipper))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("ORDER_INVALID_TRANSITION"));
    }
}
