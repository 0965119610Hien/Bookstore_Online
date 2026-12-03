package com.bookstore.ordering.domain.rule;

import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.order.BookOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dữ liệu chuỗi PlacementRule kiểm tra, và nơi gom vấn đề.
 *
 * @param available     số bán được theo sách (on_hand - reserved)
 * @param expectedTotal tổng tiền khách đã thấy; null khi chỉ xem trước (không kiểm tra đổi giá)
 * @param quotedTotal   tổng tiền tính lại theo giá hiện tại
 */
public record PlacementContext(Cart cart, Map<UUID, BookOffer> offers, Map<UUID, Integer> available,
                               Long expectedTotal, long quotedTotal, List<CheckoutIssue> issues) {

    public PlacementContext(Cart cart, Map<UUID, BookOffer> offers, Map<UUID, Integer> available,
                            Long expectedTotal, long quotedTotal) {
        this(cart, offers, available, expectedTotal, quotedTotal, new ArrayList<>());
    }

    public void addIssue(CheckoutIssue issue) {
        issues.add(issue);
    }

    public String titleOf(UUID bookId) {
        var offer = offers.get(bookId);
        return offer != null ? offer.title() : "Sách không còn tồn tại";
    }

    public boolean hasIssues() {
        return !issues.isEmpty();
    }

    /** Chỉ có vấn đề đổi giá (giỏ vẫn đặt được nếu khách đồng ý giá mới). */
    public boolean onlyPriceChanged() {
        return !issues.isEmpty() && issues.stream().allMatch(i -> i.type() == IssueType.PRICE_CHANGED);
    }
}
