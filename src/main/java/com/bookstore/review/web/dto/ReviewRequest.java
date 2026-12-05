package com.bookstore.review.web.dto;

import com.bookstore.review.application.ReviewContent;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ReviewRequest(
        @NotNull(message = "Vui lòng chọn điểm đánh giá")
        @Min(value = 1, message = "Điểm đánh giá phải từ 1 đến 5")
        @Max(value = 5, message = "Điểm đánh giá phải từ 1 đến 5")
        @Digits(integer = 1, fraction = 0, message = "Điểm đánh giá phải là số nguyên")
        BigDecimal rating,
        String comment) {

    public ReviewContent toCommand() {
        return new ReviewContent(rating.intValueExact(), comment);
    }
}
