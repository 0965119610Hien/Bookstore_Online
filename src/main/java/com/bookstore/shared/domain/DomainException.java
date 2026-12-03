package com.bookstore.shared.domain;

/** Lỗi vi phạm quy tắc nghiệp vụ. Web layer sẽ ánh xạ sang HTTP 4xx. */
public class DomainException extends RuntimeException {
    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
