package com.bookstore.payment.application.query;

import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentQueryServiceTest {
    final UUID paymentId = UUID.randomUUID();

    /** Bản giả ghi lại tham số truy vấn. */
    final class StubQueries implements PaymentQueries {
        String status = "unset";
        UUID shipperId;
        String orderNo = "unset";

        @Override
        public Page<CashPaymentView> findForStaff(String status, UUID shipperId, String orderNo, Pageable pageable) {
            this.status = status;
            this.shipperId = shipperId;
            this.orderNo = orderNo;
            return new PageImpl<>(List.of(), pageable, 0);
        }

        @Override
        public Optional<CashPaymentView> findById(UUID id) {
            return id.equals(paymentId)
                    ? Optional.of(new CashPaymentView(id, UUID.randomUUID(), "DH1", 100, "CASH", "COLLECTED", null,
                    null, null, null, null, Instant.EPOCH))
                    : Optional.empty();
        }

        @Override
        public List<ShipperCashView> outstandingByShipper() {
            return List.of();
        }
    }

    final StubQueries stub = new StubQueries();
    final PaymentQueryService service = new PaymentQueryService(stub);

    @Test
    void filters_are_normalized() {
        var shipper = UUID.randomUUID();
        service.list(" collected ", shipper, "  dh2612 ", PageRequest.of(0, 20));
        assertThat(stub.status).isEqualTo("COLLECTED");
        assertThat(stub.shipperId).isEqualTo(shipper);
        assertThat(stub.orderNo).isEqualTo("DH2612");

        service.list(" ", null, " ", PageRequest.of(0, 20));
        assertThat(stub.status).isNull();
        assertThat(stub.orderNo).isNull();
        service.list(null, null, null, PageRequest.of(0, 20));
        assertThat(stub.status).isNull();
        assertThat(stub.orderNo).isNull();
    }

    @Test
    void overly_long_order_no_is_cut_to_column_length() {
        service.list(null, null, "x".repeat(200), PageRequest.of(0, 20));
        assertThat(stub.orderNo).hasSize(20);
    }

    @Test
    void unknown_status_is_rejected() {
        assertThatThrownBy(() -> service.list("PAID", null, null, PageRequest.of(0, 20)))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("PAYMENT_STATUS_INVALID");
    }

    @Test
    void get_unknown_payment_is_not_found() {
        assertThat(service.get(paymentId).status()).isEqualTo("COLLECTED");
        assertThatThrownBy(() -> service.get(UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("PAYMENT_NOT_FOUND");
    }
}
