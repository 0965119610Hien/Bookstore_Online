package com.bookstore.ordering.domain.rule;

/** Giỏ rỗng thì dừng ngay. */
public final class CartNotEmptyRule extends PlacementRule {
    @Override
    protected boolean apply(PlacementContext context) {
        if (context.cart().isEmpty()) {
            context.addIssue(CheckoutIssue.ofCart(IssueType.CART_EMPTY, "Giỏ hàng đang trống"));
            return false;
        }
        return true;
    }
}
