package com.bookstore.shared.infrastructure.error;

import com.bookstore.shared.domain.DomainException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Ánh xạ lỗi sang ProblemDetail (RFC 9457). FE hiện `detail`; lỗi theo trường nằm ở `errors`; mọi lỗi có `code`.
 * Kế thừa ResponseEntityExceptionHandler để các lỗi chuẩn của Spring MVC (sai kiểu tham số, thiếu tham số,
 * sai method, không có đường dẫn...) ra đúng 4xx thay vì bị handler bắt-tất-cả biến thành 500.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomain(DomainException ex) {
        return problem(statusOf(ex.code()), ex.getMessage(), ex.code());
    }

    /** Mã `AUTH_*` là lỗi xác thực (401); riêng khóa tài khoản là 403; `*_NOT_FOUND` là 404; còn lại 422. */
    private static HttpStatus statusOf(String code) {
        if (code.equals("AUTH_ACCOUNT_LOCKED")) {
            return HttpStatus.FORBIDDEN;
        }
        if (code.startsWith("AUTH_")) {
            return HttpStatus.UNAUTHORIZED;
        }
        return code.endsWith("_NOT_FOUND") ? HttpStatus.NOT_FOUND : HttpStatus.UNPROCESSABLE_ENTITY;
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "Dữ liệu vừa được người khác thay đổi, vui lòng tải lại và thử lại", "CONCURRENT_MODIFICATION");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("Vi phạm ràng buộc dữ liệu", ex);
        return problem(HttpStatus.CONFLICT, "Dữ liệu vi phạm ràng buộc (trùng hoặc đang được tham chiếu)", "DATA_INTEGRITY_VIOLATION");
    }

    /** Để @PreAuthorize trả 403 thay vì bị nuốt thành 500. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleDenied(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này", "ACCESS_DENIED");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Lỗi không dự kiến", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống", "INTERNAL_ERROR");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        var pd = problem(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", "VALIDATION_FAILED");
        pd.setProperty("errors", errors);
        return createResponseEntity(pd, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        var pd = problem(HttpStatus.BAD_REQUEST, "Nội dung yêu cầu không đọc được", "MALFORMED_REQUEST");
        return createResponseEntity(pd, headers, HttpStatus.BAD_REQUEST, request);
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String code) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("code", code);
        return pd;
    }
}
