package com.bookstore.payment.domain;

/**
 * Strategy cho phương thức thanh toán: mỗi phương thức tự nói quy tắc thu tiền của nó. Thêm phương thức mới
 * (vd chuyển khoản) chỉ cần thêm một cài đặt và khai báo bean, không sửa {@link CashPayment} hay listener.
 */
public interface PaymentMethod {

    PaymentMethodType type();

    /** true nếu tiền được thu khi giao hàng thành công (shipper cầm tiền, sau đó nộp về cửa hàng). */
    boolean collectsOnDelivery();

    /** Số tiền cần thu cho đơn có tổng {@code orderTotal} (VND). */
    long amountDue(long orderTotal);
}
