package com.bookstore.identity.infrastructure.security;

import com.bookstore.identity.domain.AccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Đọc "Authorization: Bearer <jwt>". Token hợp lệ thì đặt CurrentUser vào SecurityContext;
 * không hợp lệ thì để request ẩn danh, các quy tắc phân quyền phía sau sẽ trả 401.
 * Token còn hạn vẫn bị từ chối nếu tài khoản đã bị khóa hoặc đã đổi vai trò (đối chiếu DB mỗi request),
 * nên khóa/đổi vai trò có hiệu lực ngay chứ không phải chờ access token hết hạn.
 * Cố ý không là bean để Spring không đăng ký thêm lần nữa vào chuỗi servlet.
 */
final class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final String BEARER = "Bearer ";

    private final JwtService jwt;
    private final AccountRepository accounts;

    JwtAuthenticationFilter(JwtService jwt, AccountRepository accounts) {
        this.jwt = jwt;
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER)) {
            jwt.parse(header.substring(BEARER.length()).trim()).filter(this::stillValid).ifPresent(user -> {
                var authority = new SimpleGrantedAuthority("ROLE_" + user.role());
                SecurityContextHolder.getContext()
                        .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of(authority)));
            });
        }
        chain.doFilter(request, response);
    }

    private boolean stillValid(com.bookstore.shared.application.CurrentUser user) {
        return accounts.findById(user.id())
                .filter(account -> account.isActive() && account.role().name().equals(String.valueOf(user.role())))
                .isPresent();
    }
}
