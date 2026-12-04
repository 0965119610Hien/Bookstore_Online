package com.bookstore.identity.web.dto;

import jakarta.validation.constraints.Size;

/** Lý do khóa (không bắt buộc ở API; giao diện yêu cầu nhập). Được ghi vào nhật ký thao tác. */
public record LockAccountRequest(@Size(max = 500) String reason) {
}
