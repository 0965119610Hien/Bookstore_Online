package com.bookstore.ordering.domain.order;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.bookstore.ordering.domain.order.OrderStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStatusTest {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PENDING, EnumSet.of(CONFIRMED, REJECTED, CANCELLED),
            CONFIRMED, EnumSet.of(SHIPPING, CANCELLED),
            SHIPPING, EnumSet.of(DELIVERED, RETURNED, FAILED));

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void only_transitions_in_the_design_table_are_allowed(OrderStatus from) {
        for (var to : OrderStatus.values()) {
            boolean expected = ALLOWED.getOrDefault(from, Set.of()).contains(to);
            assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(expected);
        }
    }

    @Test
    void invalid_transition_throws_domain_exception() {
        assertThatThrownBy(() -> DELIVERED.transitionTo(PENDING))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("ORDER_INVALID_TRANSITION");
    }

    @Test
    void terminal_and_reason_flags() {
        assertThat(EnumSet.allOf(OrderStatus.class).stream().filter(OrderStatus::isTerminal))
                .containsExactlyInAnyOrder(DELIVERED, REJECTED, CANCELLED, RETURNED, FAILED);
        assertThat(EnumSet.allOf(OrderStatus.class).stream().filter(OrderStatus::requiresReason))
                .containsExactlyInAnyOrder(REJECTED, CANCELLED, RETURNED, FAILED);
    }
}
