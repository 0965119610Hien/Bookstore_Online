package com.bookstore.review.infrastructure.persistence;

import com.bookstore.review.domain.Review;

final class ReviewMapper {
    private ReviewMapper() {}

    static Review toDomain(ReviewJpaEntity row) {
        return Review.restore(row.id, row.bookId, row.userId, row.orderLineId, row.rating, row.comment,
                row.status, row.hiddenBy, row.hiddenReason, row.hiddenAt, row.createdAt, row.updatedAt, row.version);
    }

    static ReviewJpaEntity toEntity(Review review) {
        var row = new ReviewJpaEntity();
        row.id = review.id();
        row.bookId = review.bookId();
        row.userId = review.userId();
        row.orderLineId = review.orderLineId();
        row.rating = review.rating();
        row.comment = review.comment();
        row.status = review.status();
        row.hiddenBy = review.hiddenBy();
        row.hiddenReason = review.hiddenReason();
        row.hiddenAt = review.hiddenAt();
        row.createdAt = review.createdAt();
        row.updatedAt = review.updatedAt();
        row.version = review.version();
        return row;
    }
}
