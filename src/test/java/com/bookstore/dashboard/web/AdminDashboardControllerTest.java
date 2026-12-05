package com.bookstore.dashboard.web;

import com.bookstore.dashboard.application.DashboardService;
import com.bookstore.dashboard.application.DashboardView;
import com.bookstore.shared.application.CurrentUser;
import com.bookstore.shared.domain.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.http.HttpStatus;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminDashboardController.class)
@Import(AdminDashboardControllerTest.Security.class)
class AdminDashboardControllerTest {
    static final UUID BOOK = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    static final UUID SHIPPER = UUID.fromString("33333333-3333-3333-3333-333333333333");

    /** Như SecurityConfig: mọi /api/** cần đăng nhập, phân quyền bằng @PreAuthorize. */
    @TestConfiguration
    @EnableMethodSecurity
    static class Security {
        @Bean
        SecurityFilterChain chain(HttpSecurity http) throws Exception {
            return http.csrf(c -> c.disable())
                    .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                    .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }
    }

    @Autowired MockMvc mvc;
    @MockitoBean DashboardService dashboard;

    static RequestPostProcessor as(String role) {
        var user = new CurrentUser(UUID.randomUUID(), role);
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    static DashboardView sample() {
        return new DashboardView(
                new DashboardView.Range(LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 4),
                        Instant.parse("2026-11-04T17:00:00Z"), Instant.parse("2026-12-04T17:00:00Z"),
                        "Asia/Ho_Chi_Minh"),
                new DashboardView.Revenue(4, 920_000, 1_040_000),
                Map.of("DELIVERED", 4L),
                List.of(new DashboardView.BestSeller(BOOK, "Dế Mèn phiêu lưu ký", 8, 680_000)),
                new DashboardView.Cash(3, 780_000, 1, 260_000, List.of(new DashboardView.ShipperCash(SHIPPER, 3, 780_000))),
                new DashboardView.Stock(97, 2, 5, 1, List.of(new DashboardView.LowStockBook(BOOK, "Dế Mèn phiêu lưu ký", 3, 1, 2))),
                Instant.parse("2026-12-04T16:30:00Z"));
    }

    @Test
    void anonymous_gets_401() throws Exception {
        mvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void non_admin_roles_get_403() throws Exception {
        for (var role : List.of("SALES_STAFF", "SHIPPER", "CUSTOMER")) {
            mvc.perform(get("/api/admin/dashboard").with(as(role))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(dashboard);
    }

    @Test
    void admin_gets_dashboard_json() throws Exception {
        when(dashboard.overview(isNull(), isNull(), isNull(), isNull())).thenReturn(sample());
        mvc.perform(get("/api/admin/dashboard").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.range.from").value("2026-11-05"))
                .andExpect(jsonPath("$.range.to").value("2026-12-04"))
                .andExpect(jsonPath("$.range.start").value("2026-11-04T17:00:00Z"))
                .andExpect(jsonPath("$.range.zone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.revenue.orderCount").value(4))
                .andExpect(jsonPath("$.revenue.subtotal").value(920000))
                .andExpect(jsonPath("$.revenue.total").value(1040000))
                .andExpect(jsonPath("$.ordersByStatus.DELIVERED").value(4))
                .andExpect(jsonPath("$.bestSellers[0].bookId").value(BOOK.toString()))
                .andExpect(jsonPath("$.bestSellers[0].title").value("Dế Mèn phiêu lưu ký"))
                .andExpect(jsonPath("$.bestSellers[0].quantity").value(8))
                .andExpect(jsonPath("$.bestSellers[0].revenue").value(680000))
                .andExpect(jsonPath("$.cash.outstandingCount").value(3))
                .andExpect(jsonPath("$.cash.outstandingAmount").value(780000))
                .andExpect(jsonPath("$.cash.remittedCount").value(1))
                .andExpect(jsonPath("$.cash.remittedAmount").value(260000))
                .andExpect(jsonPath("$.cash.outstandingByShipper[0].shipperId").value(SHIPPER.toString()))
                .andExpect(jsonPath("$.stock.activeBooks").value(97))
                .andExpect(jsonPath("$.stock.hiddenBooks").value(2))
                .andExpect(jsonPath("$.stock.lowStockThreshold").value(5))
                .andExpect(jsonPath("$.stock.lowStockCount").value(1))
                .andExpect(jsonPath("$.stock.lowStock[0].bookId").value(BOOK.toString()))
                .andExpect(jsonPath("$.stock.lowStock[0].title").value("Dế Mèn phiêu lưu ký"))
                .andExpect(jsonPath("$.stock.lowStock[0].onHand").value(3))
                .andExpect(jsonPath("$.stock.lowStock[0].reserved").value(1))
                .andExpect(jsonPath("$.stock.lowStock[0].available").value(2))
                .andExpect(jsonPath("$.generatedAt").value("2026-12-04T16:30:00Z"));
    }

    @Test
    void passes_dates_top_and_low_stock_threshold() throws Exception {
        when(dashboard.overview(any(), any(), any(), any())).thenReturn(sample());
        mvc.perform(get("/api/admin/dashboard").param("from", "2026-12-01").param("to", "2026-12-04")
                .param("top", "5").param("lowStockThreshold", "3").with(as("ADMIN"))).andExpect(status().isOk());
        verify(dashboard).overview(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4), 5, 3);
    }

    @Test
    void bad_date_is_400_and_invalid_range_is_422() throws Exception {
        mvc.perform(get("/api/admin/dashboard").param("from", "04/12/2026").with(as("ADMIN")))
                .andExpect(status().isBadRequest());
        when(dashboard.overview(any(), any(), any(), any()))
                .thenThrow(new DomainException("DASHBOARD_RANGE_INVALID", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc"));
        mvc.perform(get("/api/admin/dashboard").param("from", "2026-12-05").param("to", "2026-12-01").with(as("ADMIN")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DASHBOARD_RANGE_INVALID"))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void dashboard_is_read_only() throws Exception {
        mvc.perform(post("/api/admin/dashboard").with(as("ADMIN"))).andExpect(status().isMethodNotAllowed());
    }
}
