package com.bookstore.profile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cổng đọc sổ địa chỉ cho ordering. Chủ: profile (Dev 1). */
public interface AddressQueryPort {

    /** Địa chỉ {@code addressId} nếu nó thuộc tài khoản {@code accountId}, ngược lại rỗng. */
    Optional<AddressSnapshot> findAddress(UUID accountId, UUID addressId);

    /** Toàn bộ sổ địa chỉ của tài khoản, địa chỉ mặc định đứng đầu. */
    List<AddressSnapshot> listAddresses(UUID accountId);
}
