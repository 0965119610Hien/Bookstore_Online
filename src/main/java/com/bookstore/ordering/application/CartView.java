package com.bookstore.ordering.application;

import java.util.List;
import java.util.UUID;

/**
 * Giỏ hàng để hiển thị, giá theo catalog hiện tại.
 *
 * @param issues vấn đề sẽ chặn đặt hàng (rỗng thì đặt được)
 */
public record CartView(List<Line> lines, int totalQuantity, long subtotal, long shippingFee, long total,
                       Long freeShippingThreshold, int maxQuantityPerBook, List<CheckoutIssueView> issues) {

    /**
     * @param active            false khi sách đã ngừng bán (hoặc không còn tồn tại)
     * @param availableQuantity số còn bán được ở kho
     */
    public record Line(UUID bookId, String title, String slug, String coverUrl, long unitPrice, int quantity,
                       long lineTotal, boolean active, int availableQuantity) {
    }
}
