package com.bookstore.ordering.web;

import com.bookstore.shared.application.CurrentUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContext;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import java.util.UUID;

/**
 * Đăng nhập giả cho test controller giống JwtAuthenticationFilter của Dev 1: principal là {@link CurrentUser},
 * quyền là ROLE_&lt;role&gt;. Dùng thay {@code @WithMockUser} (principal của nó không phải CurrentUser).
 */
@Retention(RetentionPolicy.RUNTIME)
@WithSecurityContext(factory = WithCurrentUser.Factory.class)
@interface WithCurrentUser {
    String id();

    String role();

    class Factory implements WithSecurityContextFactory<WithCurrentUser> {
        @Override
        public org.springframework.security.core.context.SecurityContext createSecurityContext(WithCurrentUser user) {
            var context = SecurityContextHolder.createEmptyContext();
            var principal = new CurrentUser(UUID.fromString(user.id()), user.role());
            context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))));
            return context;
        }
    }
}
