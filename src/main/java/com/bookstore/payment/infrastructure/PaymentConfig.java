package com.bookstore.payment.infrastructure;

import com.bookstore.payment.domain.CashPaymentMethod;
import com.bookstore.payment.domain.PaymentMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Nối các lớp domain thuần Java thành bean. Thêm phương thức thanh toán mới: thêm một bean {@link PaymentMethod}. */
@Configuration(proxyBeanMethods = false)
class PaymentConfig {

    @Bean
    PaymentMethod cashPaymentMethod() {
        return new CashPaymentMethod();
    }
}
