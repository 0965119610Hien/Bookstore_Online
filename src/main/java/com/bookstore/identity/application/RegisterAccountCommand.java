package com.bookstore.identity.application;

import java.util.UUID;

/** @param actorId Admin tạo hộ, null nếu khách tự đăng ký (khi đó role phải là CUSTOMER, do web quyết định) */
public record RegisterAccountCommand(String email, String password, String fullName, String role, UUID actorId) {
}
