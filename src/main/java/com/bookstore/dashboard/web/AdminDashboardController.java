package com.bookstore.dashboard.web;

import com.bookstore.dashboard.application.DashboardService;
import com.bookstore.dashboard.application.DashboardView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Trang tổng quan của Admin. Chỉ đọc: không có API ghi. */
@RestController
@PreAuthorize("hasRole('ADMIN')")
class AdminDashboardController {
    private final DashboardService dashboard;

    AdminDashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    /**
     * @param from ngày đầu yyyy-MM-dd (tính cả, giờ Việt Nam); bỏ trống = 30 ngày gần nhất
     * @param to   ngày cuối yyyy-MM-dd (tính cả); bỏ trống = hôm nay
     * @param top  số sách bán chạy và số shipper hiển thị (1..50, mặc định 10)
     */
    @GetMapping("/api/admin/dashboard")
    DashboardView overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Integer top) {
        return dashboard.overview(from, to, top);
    }
}
