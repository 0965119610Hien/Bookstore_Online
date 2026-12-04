package com.bookstore.payment.application;

import com.bookstore.payment.domain.CashPayment;
import com.bookstore.payment.domain.CashPaymentId;
import com.bookstore.payment.domain.CashStatus;
import com.bookstore.payment.domain.PaymentMethodType;
import com.bookstore.shared.domain.DomainException;
import com.bookstore.testsupport.MutableClock;
import com.bookstore.testsupport.RecordingAuditLogger;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CashRemittanceServiceTest {
    static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    final InMemoryCashPayments payments = new InMemoryCashPayments();
    final RecordingAuditLogger audit = new RecordingAuditLogger();
    final MutableClock clock = new MutableClock(T0.plusSeconds(7200));
    final CashRemittanceService service = new CashRemittanceService(payments, audit, clock);

    final UUID shipper = UUID.randomUUID();
    final UUID staff = UUID.randomUUID();

    UUID collected(long amount) {
        var p = CashPayment.open(CashPaymentId.newId(), UUID.randomUUID(), "DH" + amount, amount,
                PaymentMethodType.CASH, T0);
        p.collect(shipper, amount, T0.plusSeconds(60));
        payments.save(p);
        return p.id().value();
    }

    UUID pending() {
        var p = CashPayment.open(CashPaymentId.newId(), UUID.randomUUID(), "DH-P", 1000, PaymentMethodType.CASH, T0);
        payments.save(p);
        return p.id().value();
    }

    static String code(Throwable e) {
        return ((DomainException) e).code();
    }

    @Test
    void remit_one_marks_remitted_by_current_staff_and_writes_audit() {
        var id = collected(260_000);

        var result = service.remit(id, staff);

        assertThat(result).isEqualTo(new RemittanceResult(1, 260_000));
        var p = payments.get(id);
        assertThat(p.status()).isEqualTo(CashStatus.REMITTED);
        assertThat(p.remittedTo()).isEqualTo(staff);
        assertThat(p.remittedAt()).isEqualTo(clock.instant());
        assertThat(audit.entries).singleElement().satisfies(e -> {
            assertThat(e.actorId()).isEqualTo(staff);
            assertThat(e.action()).isEqualTo("CASH_REMITTED");
            assertThat(e.entity()).isEqualTo("CashPayment");
            assertThat(e.entityId()).isEqualTo(id.toString());
            assertThat(e.payload()).containsEntry("orderNo", "DH260000")
                    .containsEntry("amount", 260_000L)
                    .containsEntry("collectedBy", shipper.toString());
        });
    }

    @Test
    void remit_batch_sums_amounts_and_counts_duplicates_once() {
        var a = collected(260_000);
        var b = collected(115_000);

        var result = service.remitBatch(List.of(a, b, a), staff);

        assertThat(result).isEqualTo(new RemittanceResult(2, 375_000));
        assertThat(payments.get(a).status()).isEqualTo(CashStatus.REMITTED);
        assertThat(payments.get(b).status()).isEqualTo(CashStatus.REMITTED);
        assertThat(audit.actions()).containsExactly("CASH_REMITTED", "CASH_REMITTED");
    }

    @Test
    void batch_with_one_payment_not_collected_changes_nothing() {
        var a = collected(260_000);
        var notCollected = pending();
        payments.saves = 0;

        assertThatThrownBy(() -> service.remitBatch(List.of(a, notCollected), staff))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));

        assertThat(payments.get(a).status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(payments.saves).isZero();
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void batch_with_unknown_payment_changes_nothing() {
        var a = collected(260_000);

        assertThatThrownBy(() -> service.remitBatch(List.of(a, UUID.randomUUID()), staff))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_NOT_FOUND"));
        assertThat(payments.get(a).status()).isEqualTo(CashStatus.COLLECTED);
        assertThat(audit.entries).isEmpty();
    }

    @Test
    void remitting_twice_is_rejected() {
        var id = collected(260_000);
        service.remit(id, staff);

        assertThatThrownBy(() -> service.remit(id, UUID.randomUUID()))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_INVALID_TRANSITION"));
        assertThat(payments.get(id).remittedTo()).isEqualTo(staff);
        assertThat(audit.entries).hasSize(1);
    }

    @Test
    void empty_and_oversized_batches_are_rejected() {
        assertThatThrownBy(() -> service.remitBatch(List.of(), staff))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_BATCH_EMPTY"));
        assertThatThrownBy(() -> service.remitBatch(null, staff))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_BATCH_EMPTY"));
        var tooMany = IntStream.range(0, CashRemittanceService.MAX_BATCH + 1).mapToObj(i -> UUID.randomUUID()).toList();
        assertThatThrownBy(() -> service.remitBatch(tooMany, staff))
                .satisfies(e -> assertThat(code(e)).isEqualTo("PAYMENT_BATCH_TOO_LARGE"));
    }
}
