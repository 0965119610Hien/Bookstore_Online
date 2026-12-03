package com.bookstore.ordering.application;

import com.bookstore.shared.domain.DomainException;

/** Tổng tiền đã đổi so với lúc khách xem. Web trả 409 kèm {@code newTotal} để khách xác nhận lại. */
public class OrderPriceChangedException extends DomainException {
    private final long newTotal;

    public OrderPriceChangedException(long newTotal) {
        super("ORDER_PRICE_CHANGED", "Giá sách đã thay đổi. Vui lòng kiểm tra lại tổng tiền trước khi đặt hàng.");
        this.newTotal = newTotal;
    }

    public long newTotal() {
        return newTotal;
    }
}
