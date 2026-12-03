package com.bookstore.profile;

import java.util.UUID;

/** Ảnh chụp một địa chỉ trong sổ địa chỉ, cho ordering chụp vào đơn. */
public record AddressSnapshot(UUID id, String receiverName, String receiverPhone,
                              String province, String district, String ward, String street,
                              boolean isDefault) {

    /** "Số nhà đường, Phường, Quận, Tỉnh": dạng ordering lưu vào {@code orders.shipping_address}. */
    public String fullAddress() {
        return String.join(", ", street, ward, district, province);
    }
}
