package com.bookstore.shared.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Bật {@code @PreAuthorize} trên controller của mọi module.
 * Thiếu dòng này thì {@code @PreAuthorize} bị bỏ qua âm thầm, không báo lỗi.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class MethodSecurityConfig {
}
