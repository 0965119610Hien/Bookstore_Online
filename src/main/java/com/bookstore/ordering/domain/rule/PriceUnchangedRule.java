package com.bookstore.ordering.domain.rule;

/** Tổng tiền tính lại phải bằng tổng khách đã thấy; khác thì khách phải xác nhận lại giá mới. */
public final class PriceUnchangedRule extends PlacementRule {
    @Override
    protected boolean apply(PlacementContext context) {
        if (context.expectedTotal() != null && context.expectedTotal() != context.quotedTotal()) {
            context.addIssue(CheckoutIssue.ofCart(IssueType.PRICE_CHANGED,
                    "Giá sách đã thay đổi, vui lòng kiểm tra lại tổng tiền"));
        }
        return true;
    }
}
