package com.bookstore.ordering.application;

import com.bookstore.shared.domain.DomainException;

import java.util.List;

/** Không đặt được đơn vì giỏ có vấn đề (sách ngừng bán, hết hàng...). Web trả 422 kèm danh sách {@code issues}. */
public class CheckoutRejectedException extends DomainException {
    private final List<CheckoutIssueView> issues;

    public CheckoutRejectedException(List<CheckoutIssueView> issues) {
        super("CHECKOUT_REJECTED", "Không thể đặt hàng: " + issues.stream()
                .map(i -> i.title() != null ? i.title() + " (" + i.message() + ")" : i.message())
                .reduce((a, b) -> a + "; " + b).orElse("giỏ hàng có vấn đề"));
        this.issues = List.copyOf(issues);
    }

    public List<CheckoutIssueView> issues() {
        return issues;
    }
}
