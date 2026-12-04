package com.bookstore.ordering.domain.rule;

import java.util.UUID;

/**
 * Một vấn đề chặn việc đặt đơn.
 *
 * @param bookId    sách gặp vấn đề, null nếu là vấn đề của cả giỏ
 * @param available số còn bán được (chỉ có với OUT_OF_STOCK)
 */
public record CheckoutIssue(UUID bookId, String title, IssueType type, String message, Integer available) {

    public static CheckoutIssue ofCart(IssueType type, String message) {
        return new CheckoutIssue(null, null, type, message, null);
    }
}
