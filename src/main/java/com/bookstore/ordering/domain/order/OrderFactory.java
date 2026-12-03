package com.bookstore.ordering.domain.order;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.shared.domain.DomainException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Dựng đơn từ giỏ (Factory Method): chốt giá và tên sách từ {@link BookOffer}, tính phí giao hàng.
 * Giỏ phải đã qua chuỗi PlacementRule.
 */
public final class OrderFactory {
    private final ShippingFeePolicy shippingFeePolicy;

    public OrderFactory(ShippingFeePolicy shippingFeePolicy) {
        this.shippingFeePolicy = shippingFeePolicy;
    }

    public Order fromCart(OrderId id, OrderNumber orderNo, Cart cart, Map<UUID, BookOffer> offers,
                          ShippingAddress address, String note, Instant now) {
        var lines = cart.items().stream().map(item -> {
            var offer = offers.get(item.bookId());
            if (offer == null || !offer.active()) {
                throw new DomainException("ORDER_BOOK_UNAVAILABLE", "Có sách trong giỏ đã ngừng bán");
            }
            return OrderLine.of(item.bookId(), offer.title(), offer.unitPrice(), item.quantity());
        }).toList();
        long subtotal = lines.stream().mapToLong(OrderLine::lineTotal).sum();
        return Order.place(id, orderNo, cart.customerId(), lines, address,
                shippingFeePolicy.feeFor(subtotal), note, now);
    }

    /** Tạm tính và tổng tiền nếu đặt giỏ này bây giờ (cho trang giỏ, trang thanh toán). */
    public Totals quote(Cart cart, Map<UUID, BookOffer> offers) {
        long subtotal = cart.items().stream()
                .filter(i -> offers.containsKey(i.bookId()))
                .mapToLong(i -> offers.get(i.bookId()).unitPrice() * i.quantity())
                .sum();
        long fee = cart.isEmpty() ? 0 : shippingFeePolicy.feeFor(subtotal);
        return new Totals(subtotal, fee, subtotal + fee, shippingFeePolicy.freeShippingThreshold());
    }

    public record Totals(long subtotal, long shippingFee, long total, Long freeShippingThreshold) {
    }
}
