package com.bookstore.ordering;

/**
 * Doanh thu từ đơn DELIVERED trong khoảng thời gian (theo {@code delivered_at}).
 *
 * @param subtotal tổng tiền sách, không gồm phí giao hàng (VND)
 * @param total    tổng tiền thu COD, gồm phí giao hàng (VND)
 */
public record OrderRevenue(long orderCount, long subtotal, long total) {
}
