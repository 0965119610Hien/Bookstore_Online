package com.bookstore.profile.application;

import com.bookstore.profile.domain.Address;
import java.util.UUID;

public record AddressView(UUID id, String receiverName, String receiverPhone, String province, String district,
                          String ward, String street, boolean isDefault) {

    static AddressView from(Address a) {
        return new AddressView(a.id(), a.receiverName(), a.receiverPhone(), a.province(), a.district(),
                a.ward(), a.street(), a.isDefault());
    }
}
