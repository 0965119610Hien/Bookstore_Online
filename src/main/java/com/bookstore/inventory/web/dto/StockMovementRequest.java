package com.bookstore.inventory.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StockMovementRequest(@NotBlank String type, @NotNull @Positive Integer quantity,
                                   @Size(max = 255) String note) {}
