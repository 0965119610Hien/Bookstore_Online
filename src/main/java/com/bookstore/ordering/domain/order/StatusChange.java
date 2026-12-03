package com.bookstore.ordering.domain.order;

import java.time.Instant;
import java.util.UUID;

/**
 * Một lần đổi trạng thái (entity trong aggregate Order, chỉ thêm).
 *
 * @param from null cho lần tạo đơn
 */
public record StatusChange(UUID id, OrderStatus from, OrderStatus to, UUID actorId, ActorRole actorRole,
                           String reason, Instant at) {

    static StatusChange record(OrderStatus from, OrderStatus to, Actor actor, String reason, Instant at) {
        return new StatusChange(UUID.randomUUID(), from, to, actor.id(), actor.role(), reason, at);
    }
}
