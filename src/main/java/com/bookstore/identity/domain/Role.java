package com.bookstore.identity.domain;

import com.bookstore.shared.domain.DomainException;

public enum Role {
    ADMIN, SALES_STAFF, CUSTOMER, SHIPPER;

    public static Role parse(String value) {
        if (value != null) {
            for (Role r : values()) {
                if (r.name().equals(value)) {
                    return r;
                }
            }
        }
        throw new DomainException("ROLE_INVALID", "Vai trò không hợp lệ: " + value);
    }
}
