package com.bookstore.ordering.application;

import com.bookstore.identity.AccountQueryPort;
import com.bookstore.inventory.StockReservationPort;
import com.bookstore.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Xử lý đơn của NVBH/Admin: xác nhận (chọn shipper), từ chối, hủy, đánh dấu giao thất bại.
 * Tồn kho được cập nhật trong cùng giao dịch qua {@link StockReservationPort}.
 */
@Service
public class OrderProcessingService {
    private final OrderLoader loader;
    private final StockReservationPort stock;
    private final AccountQueryPort accounts;
    private final Clock clock;

    public OrderProcessingService(OrderLoader loader, StockReservationPort stock, AccountQueryPort accounts,
                                  Clock clock) {
        this.loader = loader;
        this.stock = stock;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public void confirm(UUID orderId, UUID staffId, String staffRole, UUID shipperId) {
        if (shipperId == null || !accounts.isActiveShipper(shipperId)) {
            throw new DomainException("ORDER_SHIPPER_INVALID", "Shipper không tồn tại hoặc đã bị khóa");
        }
        var order = loader.load(orderId);
        order.confirm(Actors.of(staffId, staffRole), shipperId, clock.instant());
        loader.saveAndPublish(order);
    }

    @Transactional
    public void reject(UUID orderId, UUID staffId, String staffRole, String reason) {
        var order = loader.load(orderId);
        order.reject(Actors.of(staffId, staffRole), reason, clock.instant());
        stock.release(orderId);
        loader.saveAndPublish(order);
    }

    @Transactional
    public void cancel(UUID orderId, UUID staffId, String staffRole, String reason) {
        var order = loader.load(orderId);
        order.cancelByStaff(Actors.of(staffId, staffRole), reason, clock.instant());
        stock.release(orderId);
        loader.saveAndPublish(order);
    }

    @Transactional
    public void markFailed(UUID orderId, UUID staffId, String staffRole, String reason) {
        var order = loader.load(orderId);
        order.markFailed(Actors.of(staffId, staffRole), reason, clock.instant());
        stock.restock(orderId);
        loader.saveAndPublish(order);
    }

    @Transactional(readOnly = true)
    public List<ShipperView> listShippers() {
        return accounts.listActiveShippers().stream()
                .map(s -> new ShipperView(s.id(), s.fullName(), s.email()))
                .toList();
    }
}
