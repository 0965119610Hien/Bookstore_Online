package com.bookstore.payment.web.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Danh sách khoản thu (COLLECTED) NVBH xác nhận đã nhận tiền, tối đa 100 khoản một lần. */
public record RemitBatchRequest(
        @NotEmpty(message = "Chưa chọn khoản thu nào")
        @Size(max = 100, message = "Mỗi lần xác nhận tối đa 100 khoản")
        List<@NotNull(message = "Mã khoản thu không hợp lệ") UUID> paymentIds) {
}
