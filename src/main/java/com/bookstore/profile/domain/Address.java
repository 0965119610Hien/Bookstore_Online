package com.bookstore.profile.domain;

import com.bookstore.shared.domain.DomainException;
import java.util.UUID;

/** Địa chỉ nhận hàng trong sổ địa chỉ. Bất biến: sửa thì tạo bản mới qua with*. */
public record Address(UUID id, String receiverName, String receiverPhone, String province, String district,
                      String ward, String street, boolean isDefault) {

    public Address {
        require(receiverName, "receiverName", "Tên người nhận", 150);
        require(receiverPhone, "receiverPhone", "Số điện thoại người nhận", 20);
        require(province, "province", "Tỉnh/thành", 100);
        require(district, "district", "Quận/huyện", 100);
        require(ward, "ward", "Phường/xã", 100);
        require(street, "street", "Số nhà, đường", 255);
        receiverName = receiverName.strip();
        receiverPhone = receiverPhone.strip();
        province = province.strip();
        district = district.strip();
        ward = ward.strip();
        street = street.strip();
    }

    Address withDefault(boolean value) {
        return new Address(id, receiverName, receiverPhone, province, district, ward, street, value);
    }

    Address withDetails(String receiverName, String receiverPhone, String province, String district,
                        String ward, String street) {
        return new Address(id, receiverName, receiverPhone, province, district, ward, street, isDefault);
    }

    private static void require(String value, String field, String label, int max) {
        if (value == null || value.isBlank()) {
            throw new DomainException("ADDRESS_INVALID", label + " là bắt buộc (" + field + ")");
        }
        if (value.strip().length() > max) {
            throw new DomainException("ADDRESS_INVALID", label + " tối đa " + max + " ký tự (" + field + ")");
        }
    }
}
