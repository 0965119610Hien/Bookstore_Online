package com.bookstore.ordering.domain.order;

/** Vai trò người thực hiện một thao tác trên đơn (khớp role tài khoản). */
public enum ActorRole {
    ADMIN, SALES_STAFF, CUSTOMER, SHIPPER;

    public boolean isStaff() {
        return this == ADMIN || this == SALES_STAFF;
    }
}
