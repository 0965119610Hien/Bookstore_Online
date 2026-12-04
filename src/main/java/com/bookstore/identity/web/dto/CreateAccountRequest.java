package com.bookstore.identity.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Pattern(regexp = "ADMIN|SALES_STAFF|CUSTOMER|SHIPPER", message = "Vai trò phải là ADMIN, SALES_STAFF, CUSTOMER hoặc SHIPPER") String role) {
}
