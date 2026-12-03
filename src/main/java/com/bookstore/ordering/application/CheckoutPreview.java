package com.bookstore.ordering.application;

import java.util.List;

/** Dữ liệu trang thanh toán: giỏ (đã tính tiền), sổ địa chỉ, phương thức thanh toán. */
public record CheckoutPreview(CartView cart, List<AddressView> addresses, String paymentMethod) {
}
