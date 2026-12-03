package com.bookstore.ordering.domain.order;

/** Mã đơn hiển thị cho người dùng, vd "DH261204000123". */
public record OrderNumber(String value) {
    public OrderNumber {
        if (value == null || value.isBlank() || value.length() > 20) {
            throw new IllegalArgumentException("Mã đơn không hợp lệ: " + value);
        }
    }
}
