package com.bookstore.inventory.domain;

import com.bookstore.shared.domain.DomainException;

public enum MovementType {
    IMPORT(1), MANUAL_OUT(-1), ADJUST_IN(1), ADJUST_OUT(-1), SALE_OUT(-1), RETURN_IN(1);

    private final int direction;

    MovementType(int direction) {
        this.direction = direction;
    }

    public int delta(int quantity) {
        if (quantity <= 0) {
            throw new DomainException("STOCK_QUANTITY_INVALID", "Số lượng phải lớn hơn 0");
        }
        return direction * quantity;
    }

    public static MovementType manual(String value) {
        return switch (value) {
            case "IMPORT" -> IMPORT;
            case "MANUAL_OUT" -> MANUAL_OUT;
            case "ADJUST_IN" -> ADJUST_IN;
            case "ADJUST_OUT" -> ADJUST_OUT;
            default -> throw new DomainException("STOCK_MOVEMENT_INVALID", "Loại biến động kho không hợp lệ");
        };
    }
}
