package com.bookstore.payment.application;

import com.bookstore.payment.domain.CashPaymentMethod;
import com.bookstore.payment.domain.PaymentMethodType;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentMethodRegistryTest {

    @Test
    void new_orders_use_cash() {
        var registry = new PaymentMethodRegistry(List.of(new CashPaymentMethod()));
        assertThat(registry.forNewOrder().type()).isEqualTo(PaymentMethodType.CASH);
        assertThat(registry.of(PaymentMethodType.CASH)).isInstanceOf(CashPaymentMethod.class);
    }

    @Test
    void missing_method_is_rejected() {
        var registry = new PaymentMethodRegistry(List.of());
        assertThatThrownBy(() -> registry.of(PaymentMethodType.CASH))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code()).isEqualTo("PAYMENT_METHOD_UNSUPPORTED");
    }

    @Test
    void duplicate_method_is_a_configuration_error() {
        assertThatThrownBy(() -> new PaymentMethodRegistry(List.of(new CashPaymentMethod(), new CashPaymentMethod())))
                .isInstanceOf(IllegalStateException.class);
    }
}
