package com.bookstore.payment.application;

import com.bookstore.payment.domain.PaymentMethod;
import com.bookstore.payment.domain.PaymentMethodType;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Chọn {@link PaymentMethod} theo loại. Mỗi phương thức là một bean; thêm phương thức mới không sửa lớp này. */
@Component
public class PaymentMethodRegistry {
    private final Map<PaymentMethodType, PaymentMethod> byType = new EnumMap<>(PaymentMethodType.class);

    public PaymentMethodRegistry(List<PaymentMethod> methods) {
        for (var method : methods) {
            if (byType.putIfAbsent(method.type(), method) != null) {
                throw new IllegalStateException("Trùng phương thức thanh toán " + method.type());
            }
        }
    }

    public PaymentMethod of(PaymentMethodType type) {
        var method = byType.get(type);
        if (method == null) {
            throw new DomainException("PAYMENT_METHOD_UNSUPPORTED", "Chưa hỗ trợ phương thức thanh toán " + type);
        }
        return method;
    }

    /** Phương thức cho đơn mới. {@code OrderConfirmed} chưa mang phương thức vì cửa hàng chỉ nhận COD. */
    public PaymentMethod forNewOrder() {
        return of(PaymentMethodType.CASH);
    }
}
