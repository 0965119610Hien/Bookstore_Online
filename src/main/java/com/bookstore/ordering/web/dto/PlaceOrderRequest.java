package com.bookstore.ordering.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** @param expectedTotal tổng tiền khách thấy ở trang thanh toán (VND) */
public record PlaceOrderRequest(
        @NotNull(message = "Vui lòng chọn địa chỉ giao hàng") UUID addressId,
        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự") String note,
        @NotNull(message = "Thiếu tổng tiền") @PositiveOrZero Long expectedTotal) {
}
