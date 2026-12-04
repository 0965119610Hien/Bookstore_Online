package com.bookstore.ordering.domain.rule;

/** Dựng chuỗi rule chuẩn. Mỗi lần kiểm tra dựng chuỗi mới (rule giữ con trỏ next). */
public final class PlacementRules {
    private PlacementRules() {
    }

    /** giỏ rỗng → sách ngừng bán → số lượng tối đa → đủ tồn → giá không đổi */
    public static PlacementRule standard() {
        var head = new CartNotEmptyRule();
        head.linkWith(new BooksAvailableRule())
                .linkWith(new MaxQuantityRule())
                .linkWith(new StockAvailableRule())
                .linkWith(new PriceUnchangedRule());
        return head;
    }

    public static PlacementContext evaluate(PlacementContext context) {
        standard().check(context);
        return context;
    }
}
