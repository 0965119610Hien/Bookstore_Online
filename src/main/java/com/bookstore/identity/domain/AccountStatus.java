package com.bookstore.identity.domain;

import com.bookstore.shared.domain.DomainException;

public enum AccountStatus {
    ACTIVE, LOCKED;

    public static AccountStatus parse(String value) {
        if (value != null) {
            for (AccountStatus s : values()) {
                if (s.name().equals(value)) {
                    return s;
                }
            }
        }
        throw new DomainException("ACCOUNT_STATUS_INVALID", "Trạng thái tài khoản không hợp lệ: " + value);
    }
}
