package com.bookstore.identity.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangeRoleRequest(
        @NotBlank @Pattern(regexp = "ADMIN|SALES_STAFF|CUSTOMER|SHIPPER", message = "Vai trò phải là ADMIN, SALES_STAFF, CUSTOMER hoặc SHIPPER") String role) {
}
