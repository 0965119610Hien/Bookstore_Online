package com.bookstore.ordering;

import com.bookstore.ordering.application.CartService;
import com.bookstore.ordering.application.CheckoutFacade;
import com.bookstore.ordering.application.CustomerOrderService;
import com.bookstore.ordering.application.OrderProcessingService;
import com.bookstore.ordering.application.PlaceOrderCommand;
import com.bookstore.ordering.application.query.OrderQueryService;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.support.PostgresTestcontainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Cả ứng dụng chạy thật (profile dev → fake-ports) trên PostgreSQL 16:
 * giỏ → đặt đơn → NVBH xác nhận → shipper giao (qua OrderFulfillmentPort) → review kiểm tra được quyền đánh giá.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
@RecordApplicationEvents
class OrderingFlowIntegrationTest {
    // Sách và shipper của các adapter giả (infrastructure.fake)
    static final UUID DE_MEN = UUID.fromString("00000000-0000-0000-0000-00000000b001");   // 85.000đ
    static final UUID TAT_DEN = UUID.fromString("00000000-0000-0000-0000-00000000b002");  // 60.000đ
    static final UUID SHIPPER = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    static final UUID STAFF = UUID.randomUUID();

    @Autowired CartService carts;
    @Autowired CheckoutFacade checkout;
    @Autowired OrderProcessingService processing;
    @Autowired CustomerOrderService customerOrders;
    @Autowired OrderFulfillmentPort fulfillment;
    @Autowired PurchaseVerifierPort purchases;
    @Autowired OrderStatsPort stats;
    @Autowired OrderQueryService queries;
    @Autowired ApplicationEvents events;

    UUID placeOrder(UUID customer) {
        carts.addItem(customer, DE_MEN, 2);
        carts.addItem(customer, TAT_DEN, 1);
        var preview = checkout.preview(customer);
        assertThat(preview.cart().total()).isEqualTo(260_000); // 230.000 + 30.000 phí giao
        var address = preview.addresses().getFirst();
        assertThat(address.isDefault()).isTrue();
        return checkout.placeOrder(new PlaceOrderCommand(customer, address.id(), null, preview.cart().total())).id();
    }

    @Test
    void order_goes_from_cart_to_delivered() {
        var customer = UUID.randomUUID();
        var orderId = placeOrder(customer);
        assertThat(carts.getCart(customer).lines()).isEmpty();
        assertThat(queries.myOrder(customer, orderId).actions()).containsExactly("CANCEL");

        assertThat(queries.staffOrder(orderId).actions()).containsExactly("CONFIRM", "REJECT", "CANCEL");
        processing.confirm(orderId, STAFF, "SALES_STAFF", SHIPPER);
        fulfillment.markShipping(orderId, SHIPPER);
        assertThat(queries.staffOrder(orderId).actions()).containsExactly("FAIL");
        fulfillment.markDelivered(orderId, SHIPPER);

        var detail = queries.myOrder(customer, orderId);
        assertThat(detail.status()).isEqualTo("DELIVERED");
        assertThat(detail.actions()).isEmpty();
        assertThat(detail.history()).extracting(h -> h.toStatus())
                .containsExactly("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED");

        assertThat(events.stream(OrderConfirmed.class).filter(e -> e.orderId().equals(orderId)))
                .singleElement().satisfies(e -> {
                    assertThat(e.shipperId()).isEqualTo(SHIPPER);
                    assertThat(e.codAmount()).isEqualTo(260_000);
                });
        assertThat(events.stream(OrderDelivered.class).filter(e -> e.orderId().equals(orderId))).hasSize(1);

        var line = detail.lines().getFirst();
        assertThat(purchases.hasDelivered(customer, line.id())).isTrue();
        assertThat(stats.countByStatus().get("DELIVERED")).isPositive();
    }

    @Test
    void customer_cancels_pending_order_with_reason() {
        var customer = UUID.randomUUID();
        var orderId = placeOrder(customer);

        assertThatThrownBy(() -> customerOrders.cancel(orderId, UUID.randomUUID(), "Đặt nhầm"))
                .isInstanceOf(DomainException.class).hasMessageContaining("Không tìm thấy");
        customerOrders.cancel(orderId, customer, "Đặt nhầm");

        assertThat(queries.myOrder(customer, orderId).status()).isEqualTo("CANCELLED");
        assertThat(events.stream(OrderCancelled.class).filter(e -> e.orderId().equals(orderId)))
                .singleElement().satisfies(e -> assertThat(e.wasConfirmed()).isFalse());
    }

    @Test
    void wrong_shipper_cannot_pick_up_and_returned_needs_reason() {
        var customer = UUID.randomUUID();
        var orderId = placeOrder(customer);
        processing.confirm(orderId, STAFF, "ADMIN", SHIPPER);

        assertThatThrownBy(() -> fulfillment.markShipping(orderId, UUID.randomUUID()))
                .isInstanceOf(DomainException.class).hasMessageContaining("shipper");
        fulfillment.markShipping(orderId, SHIPPER);
        assertThatThrownBy(() -> fulfillment.markReturned(orderId, SHIPPER, " "))
                .isInstanceOf(DomainException.class);
        fulfillment.markReturned(orderId, SHIPPER, "Sách bị rách bìa");

        var detail = queries.staffOrder(orderId);
        assertThat(detail.status()).isEqualTo("RETURNED");
        assertThat(detail.reason()).isEqualTo("Sách bị rách bìa");
    }

    @Test
    void unknown_shipper_cannot_be_assigned() {
        var orderId = placeOrder(UUID.randomUUID());
        assertThatThrownBy(() -> processing.confirm(orderId, STAFF, "SALES_STAFF", UUID.randomUUID()))
                .isInstanceOf(DomainException.class).hasMessageContaining("Shipper");
    }
}
