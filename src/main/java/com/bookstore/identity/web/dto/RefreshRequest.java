package com.bookstore.identity.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Dùng cho cả refresh và đăng xuất. */
public record RefreshRequest(@NotBlank String refreshToken) {
}
