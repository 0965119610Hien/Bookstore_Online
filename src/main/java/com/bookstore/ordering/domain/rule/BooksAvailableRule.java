package com.bookstore.ordering.domain.rule;

/** Mọi sách trong giỏ phải còn tồn tại và đang bán (không HIDDEN). */
public final class BooksAvailableRule extends PlacementRule {
    @Override
    protected boolean apply(PlacementContext context) {
        for (var item : context.cart().items()) {
            var offer = context.offers().get(item.bookId());
            if (offer == null || !offer.active()) {
                context.addIssue(new CheckoutIssue(item.bookId(), context.titleOf(item.bookId()),
                        IssueType.BOOK_UNAVAILABLE, "Sách đã ngừng bán, vui lòng xóa khỏi giỏ", null));
            }
        }
        return true;
    }
}
