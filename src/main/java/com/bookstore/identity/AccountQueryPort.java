package com.bookstore.identity;

import java.util.List;
import java.util.UUID;

/** Cổng đọc tài khoản cho ordering. Chủ: identity (Dev 1). */
public interface AccountQueryPort {

    /** true nếu tài khoản tồn tại, role SHIPPER và đang ACTIVE. */
    boolean isActiveShipper(UUID accountId);

    /** Các shipper đang ACTIVE, sắp theo tên. */
    List<ShipperSummary> listActiveShippers();
}
