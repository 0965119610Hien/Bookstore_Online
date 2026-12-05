package com.bookstore.review.application;

import com.bookstore.ordering.PurchaseVerifierPort;
import com.bookstore.ordering.PurchasedLine;
import com.bookstore.review.application.query.CustomerReviewView;
import com.bookstore.review.application.query.ReviewQueries;
import com.bookstore.review.domain.Review;
import com.bookstore.review.domain.ReviewRepository;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final ReviewRepository reviews;
    private final ReviewQueries queries;
    private final PurchaseVerifierPort purchases;
    private final ReviewRatingSync ratingSync;
    private final Clock clock;

    ReviewService(ReviewRepository reviews, ReviewQueries queries, PurchaseVerifierPort purchases,
                  ReviewRatingSync ratingSync, Clock clock) {
        this.reviews = reviews;
        this.queries = queries;
        this.purchases = purchases;
        this.ratingSync = ratingSync;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<CustomerReviewView> findForOrderLine(UUID userId, UUID orderLineId) {
        var existing = queries.findOwned(orderLineId, userId);
        if (existing.isEmpty()) {
            requireDeliveredLine(userId, orderLineId);
        }
        return existing;
    }

    @Transactional
    public void create(UUID userId, UUID orderLineId, ReviewContent content) {
        var line = requireDeliveredLine(userId, orderLineId);
        var review = Review.create(reviews.nextId(), line.bookId(), userId, line.orderLineId(),
                content.rating(), content.comment(), clock.instant());
        ratingSync.save(review);
    }

    @Transactional
    public void edit(UUID userId, UUID orderLineId, ReviewContent content) {
        var review = reviews.findOwned(orderLineId, userId)
                .orElseThrow(() -> new DomainException("REVIEW_NOT_FOUND", "Không tìm thấy đánh giá"));
        review.edit(content.rating(), content.comment(), clock.instant());
        ratingSync.save(review);
    }

    private PurchasedLine requireDeliveredLine(UUID userId, UUID orderLineId) {
        return purchases.findDeliveredLine(userId, orderLineId)
                .orElseThrow(() -> new DomainException("REVIEW_LINE_NOT_ELIGIBLE",
                        "Chỉ có thể đánh giá dòng đơn hàng đã giao của bạn"));
    }
}
