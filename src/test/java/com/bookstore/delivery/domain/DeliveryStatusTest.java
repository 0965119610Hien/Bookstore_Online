package com.bookstore.delivery.domain;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.bookstore.delivery.domain.DeliveryStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeliveryStatusTest {

    /** Bảng chuyển trạng thái theo thiết kế (DEV4 backlog mục 4.1). */
    private static final Map<DeliveryStatus, Set<DeliveryStatus>> ALLOWED = Map.of(
            AWAITING_PICKUP, EnumSet.of(IN_TRANSIT, CANCELLED),
            IN_TRANSIT, EnumSet.of(DELIVERED, RETURNED, FAILED));

    @ParameterizedTest
    @EnumSource(DeliveryStatus.class)
    void only_transitions_in_the_design_table_are_allowed(DeliveryStatus from) {
        for (var to : DeliveryStatus.values()) {
            boolean expected = ALLOWED.getOrDefault(from, Set.of()).contains(to);
            assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(expected);
        }
    }

    @Test
    void invalid_transition_throws_domain_exception_with_vietnamese_labels() {
        assertThatThrownBy(() -> CANCELLED.transitionTo(IN_TRANSIT))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Đã hủy")
                .hasMessageContaining("Đang giao")
                .extracting(e -> ((DomainException) e).code()).isEqualTo("DELIVERY_INVALID_TRANSITION");
    }

    @Test
    void terminal_states() {
        assertThat(EnumSet.allOf(DeliveryStatus.class).stream().filter(DeliveryStatus::isTerminal))
                .containsExactlyInAnyOrder(DELIVERED, RETURNED, FAILED, CANCELLED);
    }

    @Test
    void values_match_database_and_frontend() {
        assertThat(DeliveryStatus.values()).extracting(Enum::name)
                .containsExactly("AWAITING_PICKUP", "IN_TRANSIT", "DELIVERED", "RETURNED", "FAILED", "CANCELLED");
    }
}
