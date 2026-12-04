package com.bookstore.payment.domain;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.bookstore.payment.domain.CashStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CashStatusTest {

    /** Bảng chuyển trạng thái theo thiết kế (DEV4 backlog mục 4.1, TONG_HOP mục 4). */
    private static final Map<CashStatus, Set<CashStatus>> ALLOWED = Map.of(
            PENDING, EnumSet.of(COLLECTED, VOIDED),
            COLLECTED, EnumSet.of(REMITTED));

    @ParameterizedTest
    @EnumSource(CashStatus.class)
    void only_transitions_in_the_design_table_are_allowed(CashStatus from) {
        for (var to : CashStatus.values()) {
            boolean expected = ALLOWED.getOrDefault(from, Set.of()).contains(to);
            assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(expected);
        }
    }

    @Test
    void invalid_transition_throws_domain_exception_with_vietnamese_labels() {
        assertThatThrownBy(() -> PENDING.transitionTo(REMITTED))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Chưa thu")
                .hasMessageContaining("Đã nộp về")
                .extracting(e -> ((DomainException) e).code()).isEqualTo("PAYMENT_INVALID_TRANSITION");
    }

    @Test
    void valid_transition_returns_target() {
        assertThat(PENDING.transitionTo(COLLECTED)).isEqualTo(COLLECTED);
        assertThat(COLLECTED.transitionTo(REMITTED)).isEqualTo(REMITTED);
    }

    @Test
    void remitted_and_voided_are_terminal() {
        assertThat(EnumSet.allOf(CashStatus.class).stream().filter(CashStatus::isTerminal))
                .containsExactlyInAnyOrder(REMITTED, VOIDED);
    }
}
