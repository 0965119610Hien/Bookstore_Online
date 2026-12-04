package com.bookstore.profile;

import java.util.Optional;
import java.util.UUID;

/** Cổng công khai của profile cho ordering (chụp địa chỉ vào đơn lúc đặt). */
public interface AddressQueryPort {

    /** Trả địa chỉ nếu nó thuộc đúng tài khoản `accountId`; ngược lại (không có hoặc của người khác) trả rỗng. */
    Optional<AddressSnapshot> findAddress(UUID accountId, UUID addressId);
}
