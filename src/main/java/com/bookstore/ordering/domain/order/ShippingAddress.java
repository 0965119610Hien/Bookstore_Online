package com.bookstore.ordering.domain.order;

import com.bookstore.shared.domain.DomainException;

/** Ảnh chụp người nhận và địa chỉ lúc đặt (value object). Sửa sổ địa chỉ không làm đổi đơn. */
public record ShippingAddress(String receiverName, String receiverPhone, String fullAddress) {
    public ShippingAddress {
        receiverName = required(receiverName, 150, "Tên người nhận");
        receiverPhone = required(receiverPhone, 20, "Số điện thoại người nhận");
        fullAddress = required(fullAddress, 500, "Địa chỉ giao hàng");
    }

    private static String required(String value, int max, String label) {
        if (value == null || value.isBlank()) {
            throw new DomainException("ORDER_ADDRESS_INVALID", label + " không được để trống");
        }
        var trimmed = value.strip();
        if (trimmed.length() > max) {
            throw new DomainException("ORDER_ADDRESS_INVALID", label + " tối đa " + max + " ký tự");
        }
        return trimmed;
    }
}
