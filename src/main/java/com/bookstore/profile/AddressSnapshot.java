package com.bookstore.profile;

import java.util.UUID;

/** Ảnh chụp địa chỉ giao hàng: đơn lưu bản sao nên sửa hoặc xóa địa chỉ sau đó không đổi đơn cũ. */
public record AddressSnapshot(
        UUID id,
        String receiverName,
        String receiverPhone,
        String province,
        String district,
        String ward,
        String street) {
}
