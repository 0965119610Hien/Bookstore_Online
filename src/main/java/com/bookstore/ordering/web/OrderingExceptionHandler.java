package com.bookstore.ordering.web;

import com.bookstore.ordering.application.CheckoutRejectedException;
import com.bookstore.ordering.application.OrderPriceChangedException;
import com.bookstore.shared.domain.DomainException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;

/**
 * Ánh xạ lỗi của module ordering sang ProblemDetail (RFC 9457), đúng định dạng FE đọc
 * ({@code detail}, {@code errors}, thêm {@code code}). Chỉ áp cho controller của ordering;
 * GlobalExceptionHandler của Dev 1 lo phần còn lại.
 */
@RestControllerAdvice(basePackages = "com.bookstore.ordering.web")
@Order(Ordered.HIGHEST_PRECEDENCE)
class OrderingExceptionHandler {

    @ExceptionHandler(CheckoutRejectedException.class)
    ProblemDetail checkoutRejected(CheckoutRejectedException e) {
        var problem = problem(HttpStatus.UNPROCESSABLE_ENTITY, "Không thể đặt hàng", e);
        problem.setProperty("issues", e.issues());
        return problem;
    }

    @ExceptionHandler(OrderPriceChangedException.class)
    ProblemDetail priceChanged(OrderPriceChangedException e) {
        var problem = problem(HttpStatus.CONFLICT, "Giá đã thay đổi", e);
        problem.setProperty("newTotal", e.newTotal());
        return problem;
    }

    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException e) {
        HttpStatus status;
        if (e.code().endsWith("_NOT_FOUND")) status = HttpStatus.NOT_FOUND;
        else if (e.code().equals("ORDER_FORBIDDEN_ACTOR")) status = HttpStatus.FORBIDDEN;
        else status = HttpStatus.UNPROCESSABLE_ENTITY;
        return problem(status, "Yêu cầu không hợp lệ", e);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail concurrentUpdate() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Đơn vừa được người khác cập nhật. Vui lòng tải lại trang rồi thử lại.");
        problem.setProperty("code", "CONCURRENT_UPDATE");
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Dữ liệu vừa thay đổi. Vui lòng thử lại.");
        problem.setProperty("code", "DATA_CONFLICT");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        var errors = new LinkedHashMap<String, String>();
        e.getBindingResult().getFieldErrors().forEach(f -> errors.putIfAbsent(f.getField(), f.getDefaultMessage()));
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Dữ liệu chưa hợp lệ");
        problem.setProperty("code", "VALIDATION_FAILED");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không đúng định dạng");
        problem.setProperty("code", "MALFORMED_REQUEST");
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String title, DomainException e) {
        var problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setTitle(title);
        problem.setProperty("code", e.code());
        return problem;
    }
}
