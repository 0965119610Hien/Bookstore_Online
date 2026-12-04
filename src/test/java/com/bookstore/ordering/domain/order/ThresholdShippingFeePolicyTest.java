package com.bookstore.ordering.domain.order;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ThresholdShippingFeePolicyTest {
    final ShippingFeePolicy policy = new ThresholdShippingFeePolicy(30_000, 300_000);

    @ParameterizedTest
    @CsvSource({"0,30000", "299999,30000", "300000,0", "1000000,0"})
    void fee_depends_on_subtotal(long subtotal, long expectedFee) {
        assertThat(policy.feeFor(subtotal)).isEqualTo(expectedFee);
    }
}
