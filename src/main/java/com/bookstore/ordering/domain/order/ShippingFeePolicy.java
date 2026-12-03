package com.bookstore.ordering.domain.order;

/** Cách tính phí giao hàng (Strategy). Đổi quy tắc chỉ cần thay cài đặt, không sửa Order. */
public interface ShippingFeePolicy {
    long feeFor(long subtotal);

    /** Tạm tính từ mức này được miễn phí, null nếu không có ưu đãi. Dùng để hiển thị gợi ý. */
    default Long freeShippingThreshold() {
        return null;
    }
}
