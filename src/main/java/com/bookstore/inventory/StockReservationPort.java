package com.bookstore.inventory;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cổng tồn kho cho ordering. Chủ: inventory (Dev 2).
 * <p>
 * Mọi hàm ghi <b>chạy trong giao dịch của bên gọi</b> (nên đặt
 * {@code @Transactional(propagation = MANDATORY)}): ordering đổi trạng thái đơn và tồn kho
 * cùng commit hoặc cùng rollback. Ordering gọi trực tiếp thay vì phát sự kiện để tránh vòng
 * phụ thuộc ordering ↔ inventory (Spring Modulith tính cả listener là phụ thuộc).
 */
public interface StockReservationPort {

    /**
     * Đặt đơn: giữ chỗ {@code reserved += qty} cho mọi dòng, tất cả hoặc không.
     * Cần dòng {@code ordering.orders} đã được ghi (FK {@code stock_reservations.order_id}).
     *
     * @throws OutOfStockException nếu một sách không đủ {@code on_hand - reserved}
     */
    void reserve(UUID orderId, List<ReservationLine> lines);

    /** PENDING/CONFIRMED → REJECTED/CANCELLED: nhả giữ chỗ, reservation → RELEASED. */
    void release(UUID orderId);

    /** CONFIRMED → SHIPPING: chốt xuất {@code on_hand -= qty, reserved -= qty}, ghi SALE_OUT, reservation → COMMITTED. */
    void commit(UUID orderId);

    /** SHIPPING → RETURNED/FAILED: nhập lại {@code on_hand += qty}, ghi RETURN_IN. */
    void restock(UUID orderId);

    /** Số có thể bán ({@code on_hand - reserved}) theo sách; sách chưa có dòng kho thì là 0. Chỉ đọc. */
    Map<UUID, Integer> availableQuantities(Collection<UUID> bookIds);
}
