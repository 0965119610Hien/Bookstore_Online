package com.bookstore.ordering.web;

import com.bookstore.ordering.application.OrderProcessingService;
import com.bookstore.ordering.application.ShipperView;
import com.bookstore.ordering.application.query.OrderDetailView;
import com.bookstore.ordering.application.query.OrderQueryService;
import com.bookstore.ordering.application.query.OrderSummaryView;
import com.bookstore.ordering.web.dto.ConfirmOrderRequest;
import com.bookstore.ordering.web.dto.ReasonRequest;
import com.bookstore.shared.application.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Hàng đợi và xử lý đơn cho NVBH, Admin. Mỗi thao tác trả về chi tiết đơn sau khi đổi. */
@RestController
@PreAuthorize("hasRole('SALES_STAFF') or hasRole('ADMIN')")
class StaffOrderController {
    private final OrderProcessingService processing;
    private final OrderQueryService queries;

    StaffOrderController(OrderProcessingService processing, OrderQueryService queries) {
        this.processing = processing;
        this.queries = queries;
    }

    /** @param q khớp một phần mã đơn hoặc SĐT người nhận */
    @GetMapping("/api/staff/orders")
    PagedModel<OrderSummaryView> list(@RequestParam(required = false) String status,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(queries.staffOrders(status, q, Pages.newestFirst(page, size)));
    }

    @GetMapping("/api/staff/orders/{orderId}")
    OrderDetailView detail(@PathVariable UUID orderId) {
        return queries.staffOrder(orderId);
    }

    @PostMapping("/api/staff/orders/{orderId}/confirm")
    OrderDetailView confirm(@PathVariable UUID orderId, @Valid @RequestBody ConfirmOrderRequest request) {
        var user = CurrentUser.get();
        processing.confirm(orderId, user.id(), user.role(), request.shipperId());
        return queries.staffOrder(orderId);
    }

    @PostMapping("/api/staff/orders/{orderId}/reject")
    OrderDetailView reject(@PathVariable UUID orderId, @Valid @RequestBody ReasonRequest request) {
        var user = CurrentUser.get();
        processing.reject(orderId, user.id(), user.role(), request.reason());
        return queries.staffOrder(orderId);
    }

    @PostMapping("/api/staff/orders/{orderId}/cancel")
    OrderDetailView cancel(@PathVariable UUID orderId, @Valid @RequestBody ReasonRequest request) {
        var user = CurrentUser.get();
        processing.cancel(orderId, user.id(), user.role(), request.reason());
        return queries.staffOrder(orderId);
    }

    @PostMapping("/api/staff/orders/{orderId}/fail")
    OrderDetailView fail(@PathVariable UUID orderId, @Valid @RequestBody ReasonRequest request) {
        var user = CurrentUser.get();
        processing.markFailed(orderId, user.id(), user.role(), request.reason());
        return queries.staffOrder(orderId);
    }

    /** Shipper đang hoạt động để chọn khi xác nhận đơn. */
    @GetMapping("/api/staff/shippers")
    List<ShipperView> shippers() {
        return processing.listShippers();
    }
}
