package com.bookstore.ordering.infrastructure.persistence;

import com.bookstore.ordering.domain.order.OrderStatus;
import com.bookstore.ordering.domain.order.PaymentMethod;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(schema = "ordering", name = "orders")
class OrderJpaEntity {
    @Id
    UUID id;

    @Column(name = "order_no", nullable = false, unique = true, length = 20)
    String orderNo;

    @Column(name = "customer_id", nullable = false)
    UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    PaymentMethod paymentMethod;

    @Column(name = "receiver_name", nullable = false, length = 150)
    String receiverName;

    @Column(name = "receiver_phone", nullable = false, length = 20)
    String receiverPhone;

    @Column(name = "shipping_address", nullable = false, length = 500)
    String shippingAddress;

    @Column(nullable = false)
    long subtotal;

    @Column(name = "shipping_fee", nullable = false)
    long shippingFee;

    @Column(nullable = false)
    long total;

    @Column(length = 500)
    String note;

    @Column(length = 500)
    String reason;

    @Column(name = "handled_by")
    UUID handledBy;

    @Column(name = "shipper_id")
    UUID shipperId;

    @Column(name = "placed_at", nullable = false)
    Instant placedAt;

    @Column(name = "confirmed_at")
    Instant confirmedAt;

    @Column(name = "delivered_at")
    Instant deliveredAt;

    /** null = bản ghi mới (Spring Data INSERT); có giá trị = UPDATE kèm kiểm tra optimistic lock. */
    @Version
    Integer version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    List<OrderItemJpaEntity> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    List<OrderStatusHistoryJpaEntity> history = new ArrayList<>();

    protected OrderJpaEntity() {
    }

    OrderJpaEntity(UUID id) {
        this.id = id;
    }
}
