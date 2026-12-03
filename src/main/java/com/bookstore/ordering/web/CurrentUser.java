package com.bookstore.ordering.web;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/**
 * Người dùng hiện tại theo hợp đồng bảo mật (CLAUDE.md): tên principal là accountId,
 * quyền là ROLE_<role>. Thay bằng CurrentUser dùng chung khi Dev 1 làm xong.
 */
record CurrentUser(UUID id, String role) {

    static CurrentUser get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Chưa đăng nhập");
        }
        UUID id;
        try {
            id = UUID.fromString(auth.getName());
        } catch (IllegalArgumentException e) {
            throw new AuthenticationCredentialsNotFoundException("Principal không phải accountId: " + auth.getName());
        }
        var role = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Tài khoản không có role"));
        return new CurrentUser(id, role);
    }
}
