package com.bookstore.ordering.application.query;

import com.bookstore.ordering.domain.order.OrderStatus;
import com.bookstore.shared.domain.DomainException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Đọc đơn cho khách và NVBH, kèm kiểm tra quyền sở hữu và danh sách thao tác được phép. */
@Service
@Transactional(readOnly = true)
public class OrderQueryService {
    private final OrderQueries queries;

    public OrderQueryService(OrderQueries queries) {
        this.queries = queries;
    }

    public Page<OrderSummaryView> myOrders(UUID customerId, Pageable pageable) {
        return queries.findByCustomer(customerId, pageable);
    }

    /** Đơn của người khác cũng trả "không tìm thấy" để không lộ đơn tồn tại. */
    public OrderDetailView myOrder(UUID customerId, UUID orderId) {
        var detail = queries.findDetail(orderId)
                .filter(d -> d.customerId().equals(customerId))
                .orElseThrow(OrderQueryService::notFound);
        var status = OrderStatus.valueOf(detail.status());
        return detail.withActions(status == OrderStatus.PENDING ? List.of("CANCEL") : List.of());
    }

    public Page<OrderSummaryView> staffOrders(String status, String keyword, Pageable pageable) {
        String normalizedStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                normalizedStatus = OrderStatus.valueOf(status.strip().toUpperCase(Locale.ROOT)).name();
            } catch (IllegalArgumentException e) {
                throw new DomainException("ORDER_STATUS_INVALID", "Trạng thái không hợp lệ: " + status);
            }
        }
        var q = keyword == null || keyword.isBlank() ? null : keyword.strip();
        return queries.search(normalizedStatus, q, pageable);
    }

    public OrderDetailView staffOrder(UUID orderId) {
        var detail = queries.findDetail(orderId).orElseThrow(OrderQueryService::notFound);
        return detail.withActions(staffActions(OrderStatus.valueOf(detail.status())));
    }

    /** Suy ra từ bảng chuyển trạng thái, để FE không phải tự chép lại. */
    static List<String> staffActions(OrderStatus status) {
        var actions = new ArrayList<String>();
        if (status.canMoveTo(OrderStatus.CONFIRMED)) actions.add("CONFIRM");
        if (status.canMoveTo(OrderStatus.REJECTED)) actions.add("REJECT");
        if (status.canMoveTo(OrderStatus.CANCELLED)) actions.add("CANCEL");
        if (status.canMoveTo(OrderStatus.FAILED)) actions.add("FAIL");
        return actions;
    }

    private static DomainException notFound() {
        return new DomainException("ORDER_NOT_FOUND", "Không tìm thấy đơn hàng");
    }
}
