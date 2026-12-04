package com.bookstore.ordering.application;

import com.bookstore.ordering.domain.order.Actor;
import com.bookstore.ordering.domain.order.ActorRole;
import com.bookstore.shared.domain.DomainException;

import java.util.UUID;

/** Dựng {@link Actor} từ id + tên role (web không import kiểu domain). */
final class Actors {
    private Actors() {
    }

    static Actor of(UUID id, String role) {
        try {
            return new Actor(id, ActorRole.valueOf(role));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("ORDER_FORBIDDEN_ACTOR", "Vai trò không hợp lệ: " + role);
        }
    }
}
