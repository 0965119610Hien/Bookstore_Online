package com.bookstore.identity;

import java.util.List;
import java.util.UUID;

/** Cổng công khai của identity cho ordering (NVBH chọn shipper khi xác nhận đơn). */
public interface AccountQueryPort {

    /** true nếu tài khoản tồn tại, có role SHIPPER và đang ACTIVE. */
    boolean isActiveShipper(UUID accountId);

    /** Các shipper đang ACTIVE, sắp theo email. */
    List<ShipperSnapshot> listShippers();
}
