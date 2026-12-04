package com.bookstore.ordering.web;

import com.bookstore.ordering.application.CheckoutRejectedException;
import com.bookstore.ordering.application.OrderPriceChangedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Hai lỗi đặt hàng cần thêm trường cho FE. Mọi lỗi khác (DomainException, validation, optimistic lock...)
 * để GlobalExceptionHandler của shared xử lý. Ưu tiên cao hơn vì hai lỗi này cũng là DomainException.
 */
@RestControllerAdvice(basePackages = "com.bookstore.ordering.web")
@Order(Ordered.HIGHEST_PRECEDENCE)
class OrderingExceptionHandler {

    /** 422 kèm danh sách sách lỗi (ngừng bán, hết hàng, quá số lượng). */
    @ExceptionHandler(CheckoutRejectedException.class)
    ProblemDetail checkoutRejected(CheckoutRejectedException e) {
        var problem = problem(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage(), e.code());
        problem.setProperty("issues", e.issues());
        return problem;
    }

    /** 409 kèm tổng tiền mới để khách xác nhận lại. */
    @ExceptionHandler(OrderPriceChangedException.class)
    ProblemDetail priceChanged(OrderPriceChangedException e) {
        var problem = problem(HttpStatus.CONFLICT, e.getMessage(), e.code());
        problem.setProperty("newTotal", e.newTotal());
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String code) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
