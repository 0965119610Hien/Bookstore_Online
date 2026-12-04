package com.bookstore.ordering.domain.order;

/** Đồng giá {@code flatFee}, miễn phí khi tạm tính từ {@code freeFrom} (mặc định 30.000đ, từ 300.000đ). */
public final class ThresholdShippingFeePolicy implements ShippingFeePolicy {
    private final long flatFee;
    private final long freeFrom;

    public ThresholdShippingFeePolicy(long flatFee, long freeFrom) {
        if (flatFee < 0 || freeFrom < 0) throw new IllegalArgumentException("Phí và ngưỡng phải >= 0");
        this.flatFee = flatFee;
        this.freeFrom = freeFrom;
    }

    @Override
    public long feeFor(long subtotal) {
        return subtotal >= freeFrom ? 0 : flatFee;
    }

    @Override
    public Long freeShippingThreshold() {
        return freeFrom;
    }
}
