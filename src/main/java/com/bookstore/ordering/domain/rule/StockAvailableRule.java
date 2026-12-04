package com.bookstore.ordering.domain.rule;

/**
 * Kiểm tra trước số tồn để báo lỗi dễ hiểu. Đây không phải chốt chặn cuối: giữ chỗ nguyên tử ở
 * inventory mới quyết định (hai khách đặt cùng lúc cuốn cuối cùng thì chỉ một người được).
 */
public final class StockAvailableRule extends PlacementRule {
    @Override
    protected boolean apply(PlacementContext context) {
        for (var item : context.cart().items()) {
            var offer = context.offers().get(item.bookId());
            if (offer == null || !offer.active()) continue; // đã báo ở BooksAvailableRule
            int available = context.available().getOrDefault(item.bookId(), 0);
            if (item.quantity() > available) {
                var message = available == 0 ? "Sách đã hết hàng" : "Chỉ còn " + available + " cuốn";
                context.addIssue(new CheckoutIssue(item.bookId(), offer.title(), IssueType.OUT_OF_STOCK,
                        message, available));
            }
        }
        return true;
    }
}
