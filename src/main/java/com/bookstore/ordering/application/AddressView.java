package com.bookstore.ordering.application;

import java.util.UUID;

/** Địa chỉ trong sổ địa chỉ của khách, để chọn ở trang thanh toán. */
public record AddressView(UUID id, String receiverName, String receiverPhone, String fullAddress, boolean isDefault) {
}
