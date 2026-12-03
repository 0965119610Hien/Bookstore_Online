package com.bookstore.ordering.infrastructure;

import com.bookstore.ordering.domain.order.OrderFactory;
import com.bookstore.ordering.domain.order.ShippingFeePolicy;
import com.bookstore.ordering.domain.order.ThresholdShippingFeePolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Nối các lớp domain thuần Java (không có annotation Spring) thành bean. */
@Configuration(proxyBeanMethods = false)
class OrderingConfig {

    @Bean
    ShippingFeePolicy shippingFeePolicy(@Value("${app.ordering.shipping.flat-fee:30000}") long flatFee,
                                        @Value("${app.ordering.shipping.free-from:300000}") long freeFrom) {
        return new ThresholdShippingFeePolicy(flatFee, freeFrom);
    }

    @Bean
    OrderFactory orderFactory(ShippingFeePolicy shippingFeePolicy) {
        return new OrderFactory(shippingFeePolicy);
    }
}
