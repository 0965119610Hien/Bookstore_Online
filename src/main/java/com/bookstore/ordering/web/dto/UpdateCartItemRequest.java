package com.bookstore.ordering.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateCartItemRequest(
        @Min(value = 1, message = "Số lượng phải từ 1 trở lên")
        @Max(value = 10, message = "Mỗi đầu sách tối đa 10 cuốn") int quantity) {
}
