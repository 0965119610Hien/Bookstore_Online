package com.bookstore.ordering.domain.rule;

/**
 * Một mắt xích trong chuỗi kiểm tra trước khi đặt đơn (Chain of Responsibility).
 * Mỗi rule ghi vấn đề vào {@link PlacementContext} rồi quyết định có chuyển cho rule sau không.
 */
public abstract class PlacementRule {
    private PlacementRule next;

    /** Nối rule sau, trả về rule sau để viết liền: {@code a.linkWith(b).linkWith(c)}. */
    public PlacementRule linkWith(PlacementRule next) {
        this.next = next;
        return next;
    }

    public final void check(PlacementContext context) {
        if (apply(context) && next != null) {
            next.check(context);
        }
    }

    /** @return true để chạy tiếp rule sau, false để dừng chuỗi (vd giỏ rỗng thì không cần kiểm tra gì thêm) */
    protected abstract boolean apply(PlacementContext context);
}
