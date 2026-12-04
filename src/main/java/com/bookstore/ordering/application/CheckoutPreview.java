package com.bookstore.ordering.application;

/** Dữ liệu trang thanh toán: giỏ (đã tính tiền, kèm vấn đề nếu có), phương thức thanh toán. */
public record CheckoutPreview(CartView cart, String paymentMethod) {
}
