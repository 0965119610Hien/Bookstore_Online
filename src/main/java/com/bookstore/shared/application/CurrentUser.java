package com.bookstore.shared.application;

import com.bookstore.shared.domain.DomainException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Người dùng đang đăng nhập (id và role lấy từ JWT). Đây cũng là principal trong SecurityContext.
 * Kiểm tra sở hữu phải dùng id này, không tin id do client gửi.
 */
public record CurrentUser(UUID id, String role) {

    public static Optional<CurrentUser> find() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public static CurrentUser get() {
        return find().orElseThrow(() -> new DomainException("AUTH_UNAUTHENTICATED", "Chưa đăng nhập"));
    }

    public boolean hasRole(String expected) {
        return role.equals(expected);
    }
}
