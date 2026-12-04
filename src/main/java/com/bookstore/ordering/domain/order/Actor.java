package com.bookstore.ordering.domain.order;

import java.util.Objects;
import java.util.UUID;

/** Ai thực hiện thao tác: id tài khoản + vai trò. */
public record Actor(UUID id, ActorRole role) {
    public Actor {
        Objects.requireNonNull(id, "actor id");
        Objects.requireNonNull(role, "actor role");
    }
}
