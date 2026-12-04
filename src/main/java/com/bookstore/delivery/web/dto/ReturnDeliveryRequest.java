package com.bookstore.delivery.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Khách không hài lòng, trả hàng: lý do bắt buộc. */
public record ReturnDeliveryRequest(
        @NotBlank(message = "Vui lòng nhập lý do khách trả hàng")
        @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {
}
