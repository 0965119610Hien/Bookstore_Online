package com.bookstore.ordering.domain.order;

import com.bookstore.ordering.OrderCancelled;
import com.bookstore.ordering.OrderConfirmed;
import com.bookstore.ordering.OrderDelivered;
import com.bookstore.ordering.OrderFailed;
import com.bookstore.ordering.OrderRejected;
import com.bookstore.ordering.OrderReturned;
import com.bookstore.ordering.OrderShipping;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {
    static final Instant NOW = Instant.parse("2026-12-04T03:00:00Z");
    static final UUID CUSTOMER = UUID.randomUUID();
    static final UUID SHIPPER = UUID.randomUUID();
    static final Actor STAFF = new Actor(UUID.randomUUID(), ActorRole.SALES_STAFF);

    static Order newOrder() {
        var lines = List.of(
                OrderLine.of(UUID.randomUUID(), "Dế Mèn phiêu lưu ký", 85_000, 2),
                OrderLine.of(UUID.randomUUID(), "Tắt đèn", 60_000, 1));
        var address = new ShippingAddress("Nguyễn Văn A", "0905123456", "12 Lê Duẩn, Hải Châu 1, Hải Châu, Đà Nẵng");
        return Order.place(OrderId.newId(), new OrderNumber("DH261204000001"), CUSTOMER, lines, address,
                30_000, "  Giao giờ hành chính ", NOW);
    }

    static String code(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void place_computes_totals_and_records_history() {
        var order = newOrder();
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.subtotal()).isEqualTo(230_000);
        assertThat(order.shippingFee()).isEqualTo(30_000);
        assertThat(order.total()).isEqualTo(260_000);
        assertThat(order.note()).isEqualTo("Giao giờ hành chính");
        assertThat(order.history()).singleElement().satisfies(h -> {
            assertThat(h.from()).isNull();
            assertThat(h.to()).isEqualTo(OrderStatus.PENDING);
            assertThat(h.actorRole()).isEqualTo(ActorRole.CUSTOMER);
        });
        assertThat(order.pullEvents()).isEmpty();
    }

    @Test
    void place_rejects_empty_and_duplicate_lines() {
        var address = new ShippingAddress("A", "1", "x");
        assertThatThrownBy(() -> Order.place(OrderId.newId(), new OrderNumber("DH1"), CUSTOMER, List.of(), address, 0, null, NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_EMPTY"));
        var book = UUID.randomUUID();
        var dup = List.of(OrderLine.of(book, "A", 1, 1), OrderLine.of(book, "A", 1, 1));
        assertThatThrownBy(() -> Order.place(OrderId.newId(), new OrderNumber("DH1"), CUSTOMER, dup, address, 0, null, NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_DUPLICATE_BOOK"));
    }

    @Test
    void confirm_sets_shipper_and_publishes_event_with_delivery_info() {
        var order = newOrder();
        order.confirm(STAFF, SHIPPER, NOW);

        assertThat(order.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.shipperId()).isEqualTo(SHIPPER);
        assertThat(order.handledBy()).isEqualTo(STAFF.id());
        assertThat(order.confirmedAt()).isEqualTo(NOW);
        assertThat(order.pullEvents()).singleElement().isInstanceOfSatisfying(OrderConfirmed.class, e -> {
            assertThat(e.shipperId()).isEqualTo(SHIPPER);
            assertThat(e.codAmount()).isEqualTo(260_000);
            assertThat(e.receiverPhone()).isEqualTo("0905123456");
            assertThat(e.orderNo()).isEqualTo("DH261204000001");
        });
    }

    @Test
    void customer_cannot_act_as_staff() {
        var customer = new Actor(CUSTOMER, ActorRole.CUSTOMER);
        assertThatThrownBy(() -> newOrder().confirm(customer, SHIPPER, NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_FORBIDDEN_ACTOR"));
    }

    @Test
    void reject_requires_reason() {
        var order = newOrder();
        assertThatThrownBy(() -> order.reject(STAFF, "  ", NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_REASON_REQUIRED"));
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.history()).hasSize(1);

        order.reject(STAFF, "Hết hàng ở kho", NOW);
        assertThat(order.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.reason()).isEqualTo("Hết hàng ở kho");
        assertThat(order.pullEvents()).singleElement().isInstanceOf(OrderRejected.class);
    }

    @Test
    void customer_cancels_own_pending_order_only() {
        var order = newOrder();
        assertThatThrownBy(() -> order.cancelByCustomer(UUID.randomUUID(), "Đặt nhầm", NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_NOT_FOUND"));

        order.cancelByCustomer(CUSTOMER, "Đặt nhầm", NOW);
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.pullEvents()).singleElement().isInstanceOfSatisfying(OrderCancelled.class,
                e -> assertThat(e.wasConfirmed()).isFalse());
    }

    @Test
    void customer_cannot_cancel_after_confirmation_but_staff_can() {
        var order = newOrder();
        order.confirm(STAFF, SHIPPER, NOW);
        order.pullEvents();
        assertThatThrownBy(() -> order.cancelByCustomer(CUSTOMER, "Đổi ý", NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_CANNOT_CANCEL"));

        order.cancelByStaff(STAFF, "Khách gọi điện hủy", NOW);
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.pullEvents()).singleElement().isInstanceOfSatisfying(OrderCancelled.class,
                e -> assertThat(e.wasConfirmed()).isTrue());
    }

    @Test
    void only_assigned_shipper_moves_the_order() {
        var order = newOrder();
        order.confirm(STAFF, SHIPPER, NOW);
        assertThatThrownBy(() -> order.markShipping(UUID.randomUUID(), NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_WRONG_SHIPPER"));
    }

    @Test
    void happy_path_to_delivered() {
        var order = newOrder();
        order.confirm(STAFF, SHIPPER, NOW);
        order.markShipping(SHIPPER, NOW.plusSeconds(60));
        order.markDelivered(SHIPPER, NOW.plusSeconds(120));

        assertThat(order.status()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.deliveredAt()).isEqualTo(NOW.plusSeconds(120));
        assertThat(order.pullEvents()).hasExactlyElementsOfTypes(
                OrderConfirmed.class, OrderShipping.class, OrderDelivered.class);
        assertThat(order.history()).extracting(StatusChange::to).containsExactly(
                OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.SHIPPING, OrderStatus.DELIVERED);
        assertThat(order.history().get(2).actorRole()).isEqualTo(ActorRole.SHIPPER);
    }

    @Test
    void returned_and_failed_need_reason_and_shipping_state() {
        var returned = newOrder();
        returned.confirm(STAFF, SHIPPER, NOW);
        returned.markShipping(SHIPPER, NOW);
        assertThatThrownBy(() -> returned.markReturned(SHIPPER, null, NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_REASON_REQUIRED"));
        returned.markReturned(SHIPPER, "Sách bị rách bìa", NOW);
        assertThat(returned.status()).isEqualTo(OrderStatus.RETURNED);
        assertThat(returned.pullEvents()).last().isInstanceOf(OrderReturned.class);

        var notShipping = newOrder();
        notShipping.confirm(STAFF, SHIPPER, NOW);
        assertThatThrownBy(() -> notShipping.markFailed(STAFF, "Không liên lạc được", NOW))
                .satisfies(e -> assertThat(code(e)).isEqualTo("ORDER_INVALID_TRANSITION"));

        notShipping.markShipping(SHIPPER, NOW);
        notShipping.markFailed(STAFF, "Không liên lạc được", NOW);
        assertThat(notShipping.pullEvents()).last().isInstanceOf(OrderFailed.class);
    }
}
