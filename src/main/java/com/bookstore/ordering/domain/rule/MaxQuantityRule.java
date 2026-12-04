package com.bookstore.ordering.domain.rule;

import com.bookstore.ordering.domain.Limits;

/** Mỗi đầu sách tối đa {@link Limits#MAX_QUANTITY_PER_BOOK} cuốn. */
public final class MaxQuantityRule extends PlacementRule {
    @Override
    protected boolean apply(PlacementContext context) {
        for (var item : context.cart().items()) {
            if (item.quantity() > Limits.MAX_QUANTITY_PER_BOOK) {
                context.addIssue(new CheckoutIssue(item.bookId(), context.titleOf(item.bookId()),
                        IssueType.MAX_QUANTITY_EXCEEDED,
                        "Mỗi đầu sách chỉ mua tối đa " + Limits.MAX_QUANTITY_PER_BOOK + " cuốn", null));
            }
        }
        return true;
    }
}
