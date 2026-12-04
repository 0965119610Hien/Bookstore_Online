package com.bookstore.identity.infrastructure.security;

import com.bookstore.identity.application.AuthProperties;
import com.bookstore.identity.domain.AccountRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Chuỗi bảo mật không trạng thái (JWT). Guest chỉ được gọi các API đăng ký/đăng nhập và đọc dữ liệu sách;
 * mọi đường dẫn khác cần đăng nhập, quyền theo role đặt bằng @PreAuthorize ở controller.
 */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt, AccountRepository accounts,
                                         ObjectMapper mapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        // Guest xem sách, tác giả, nhà xuất bản, danh mục, đánh giá
                        .requestMatchers(HttpMethod.GET,
                                "/api/books/**", "/api/authors/**", "/api/publishers/**",
                                "/api/categories/**", "/api/reviews/**").permitAll()
                        .requestMatchers("/error", "/actuator/health/**", "/actuator/info",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> write(res, mapper, HttpStatus.UNAUTHORIZED,
                                "Chưa đăng nhập hoặc phiên đã hết hạn", "AUTH_UNAUTHENTICATED"))
                        .accessDeniedHandler((req, res, e) -> write(res, mapper, HttpStatus.FORBIDDEN,
                                "Bạn không có quyền thực hiện thao tác này", "ACCESS_DENIED")))
                .addFilterBefore(new JwtAuthenticationFilter(jwt, accounts), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** Không dùng UserDetailsService; khai báo rỗng để Spring Boot không tạo tài khoản "user" mật khẩu ngẫu nhiên. */
    @Bean
    UserDetailsService noUserDetails() {
        return username -> {
            throw new UsernameNotFoundException(username);
        };
    }

    private static void write(HttpServletResponse res, ObjectMapper mapper, HttpStatus status, String detail, String code)
            throws IOException {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        res.setStatus(status.value());
        res.setContentType("application/problem+json;charset=UTF-8");
        mapper.writeValue(res.getOutputStream(), problem);
    }
}
