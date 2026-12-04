package com.bookstore.payment.domain;

/** Tiền mặt khi giao hàng (COD): shipper thu đủ tổng đơn lúc giao, sau đó nộp về cửa hàng. */
public final class CashPaymentMethod implements PaymentMethod {

    @Override
    public PaymentMethodType type() {
        return PaymentMethodType.CASH;
    }

    @Override
    public boolean collectsOnDelivery() {
        return true;
    }

    @Override
    public long amountDue(long orderTotal) {
        return orderTotal;
    }
}
