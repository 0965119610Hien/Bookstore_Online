package com.bookstore.ordering.application;

import com.bookstore.ordering.domain.rule.CheckoutIssue;

import java.util.UUID;

/** Vấn đề chặn đặt đơn, dạng trả cho web. {@code type}: CART_EMPTY, BOOK_UNAVAILABLE, MAX_QUANTITY_EXCEEDED, OUT_OF_STOCK, PRICE_CHANGED. */
public record CheckoutIssueView(UUID bookId, String title, String type, String message, Integer available) {

    static CheckoutIssueView from(CheckoutIssue issue) {
        return new CheckoutIssueView(issue.bookId(), issue.title(), issue.type().name(), issue.message(),
                issue.available());
    }
}
