package com.bookstore.payment.domain;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CashPaymentTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    final UUID orderId = UUID.randomUUID();
    final UUID shipper = UUID.randomUUID();
    final UUID staff = UUID.randomUUID();

    CashPayment pending() {
        return CashPayment.open(CashPaymentId.newId(), orderId, "DH261204000001", 260_000, PaymentMethodType.CASH, T0);
    }

    CashPayment collected() {
        var p = pending();
        p.collect(shipper, 260_000, T0.plusSeconds(60));
        return p;
    }

    static String code(Throwable e) {
        return ((DomainException) e).code();
    }

    // ---------------------------------------------------------------- mở

    @Test
    void open_creates_pending_payment() {
        var p = pending();
        assertThat(p.status()).isEqualTo(CashStatus.PENDING);
        assertThat(p.orderId()).isEqualTo(orderId);
        assertThat(p.orderNo()).isEqualTo("DH261204000001");
        assertThat(p.amount()).isEqualTo(260_000);
        assertThat(p.method()).isEqualTo(PaymentMethodType.CASH);
        assertThat(p.createdAt()).isEqualTo(T0);
        assertThat(p.collectedBy()).isNull();
        assertThat(p.version()).isNull();
    }

    @Test
    void open_rejects_missing_data_and_negative_amount() {
        assertThatThrownBy(() -> CashPayment.open(CashPaymentId.newId(), null, "DH1", 1, PaymentMethodType.CASH, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
        assertThatThrownBy(() -> CashPayment.open(CashPaymentId.newId(), orderId, " ", 1, PaymentMethodType.CASH, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
        assertThatThrownBy(() -> CashPayment.open(CashPaymentId.newId(), orderId, "DH1", 1, null, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
        assertThatThrownBy(() -> CashPayment.open(CashPaymentId.newId(), orderId, "DH1", -1, PaymentMethodType.CASH, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
    }

    // ---------------------------------------------------------------- thu

    @Test
    void collect_records_shipper_and_time() {
        var p = pending();
        assertThat(p.collect(shipper, 260_000, T0.plusSeconds(60))).isTrue();
        assertThat(p.status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(p.collectedBy()).isEqualTo(shipper);
        assertThat(p.collectedAt()).isEqualTo(T0.plusSeconds(60));
    }

    @Test
    void collect_replayed_by_same_shipper_is_ignored_even_after_remit() {
        var p = collected();
        assertThat(p.collect(shipper, 260_000, T0.plusSeconds(999))).isFalse();
        assertThat(p.collectedAt()).isEqualTo(T0.plusSeconds(60));

        p.remit(staff, T0.plusSeconds(120));
        assertThat(p.collect(shipper, 260_000, T0.plusSeconds(999))).isFalse();
        assertThat(p.status()).isEqualTo(CashStatus.REMITTED);
    }

    @Test
    void collect_by_another_shipper_after_collected_is_rejected() {
        var p = collected();
        assertThatThrownBy(() -> p.collect(UUID.randomUUID(), 260_000, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));
        assertThat(p.collectedBy()).isEqualTo(shipper);
    }

    @Test
    void collect_with_wrong_amount_is_rejected_and_nothing_changes() {
        var p = pending();
        assertThatThrownBy(() -> p.collect(shipper, 200_000, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_AMOUNT_MISMATCH"));
        assertThat(p.status()).isEqualTo(CashStatus.PENDING);
        assertThat(p.collectedBy()).isNull();
    }

    @Test
    void collect_voided_payment_is_rejected() {
        var p = pending();
        p.voidPayment(T0);
        assertThatThrownBy(() -> p.collect(shipper, 260_000, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));
    }

    @Test
    void collect_without_shipper_is_rejected() {
        assertThatThrownBy(() -> pending().collect(null, 260_000, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
    }

    // ---------------------------------------------------------------- nộp về

    @Test
    void remit_moves_collected_to_remitted() {
        var p = collected();
        p.remit(staff, T0.plusSeconds(3600));
        assertThat(p.status()).isEqualTo(CashStatus.REMITTED);
        assertThat(p.remittedTo()).isEqualTo(staff);
        assertThat(p.remittedAt()).isEqualTo(T0.plusSeconds(3600));
        assertThat(p.collectedBy()).isEqualTo(shipper);
    }

    @Test
    void remit_is_only_allowed_from_collected() {
        assertThatThrownBy(() -> pending().remit(staff, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));

        var voided = pending();
        voided.voidPayment(T0);
        assertThatThrownBy(() -> voided.remit(staff, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));

        var remitted = collected();
        remitted.remit(staff, T0);
        assertThatThrownBy(() -> remitted.remit(staff, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));
    }

    @Test
    void remit_without_staff_is_rejected() {
        var p = collected();
        assertThatThrownBy(() -> p.remit(null, T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID"));
        assertThat(p.status()).isEqualTo(CashStatus.COLLECTED);
    }

    // ---------------------------------------------------------------- hủy

    @Test
    void void_pending_is_idempotent() {
        var p = pending();
        assertThat(p.voidPayment(T0.plusSeconds(60))).isTrue();
        assertThat(p.status()).isEqualTo(CashStatus.VOIDED);
        assertThat(p.voidedAt()).isEqualTo(T0.plusSeconds(60));

        assertThat(p.voidPayment(T0.plusSeconds(120))).isFalse();
        assertThat(p.voidedAt()).isEqualTo(T0.plusSeconds(60));
    }

    @Test
    void collected_money_cannot_be_voided() {
        var p = collected();
        assertThatThrownBy(() -> p.voidPayment(T0))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));
        assertThat(p.status()).isEqualTo(CashStatus.COLLECTED);
    }

    @Test
    void cash_method_collects_full_total_on_delivery() {
        var cash = new CashPaymentMethod();
        assertThat(cash.type()).isEqualTo(PaymentMethodType.CASH);
        assertThat(cash.collectsOnDelivery()).isTrue();
        assertThat(cash.amountDue(260_000)).isEqualTo(260_000);
    }
}
