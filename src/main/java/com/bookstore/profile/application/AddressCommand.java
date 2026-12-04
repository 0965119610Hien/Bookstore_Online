package com.bookstore.profile.application;

/** @param makeDefault chỉ có tác dụng khi thêm địa chỉ; đổi mặc định cho địa chỉ có sẵn dùng setDefault */
public record AddressCommand(String receiverName, String receiverPhone, String province, String district,
                             String ward, String street, boolean makeDefault) {
}
