package com.bookstore.ordering.web.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConfirmOrderRequest(@NotNull(message = "Vui lòng chọn shipper") UUID shipperId) {
}
