package com.bookstore.review.application;

import com.bookstore.catalog.BookRatingPort;
import com.bookstore.review.domain.Review;
import com.bookstore.review.domain.ReviewRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReviewRatingSync {
    private final ReviewRepository reviews;
    private final BookRatingPort ratings;

    ReviewRatingSync(ReviewRepository reviews, BookRatingPort ratings) {
        this.reviews = reviews;
        this.ratings = ratings;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void save(Review review) {
        var bookId = review.bookId();
        ratings.lockBook(bookId);
        reviews.save(review);
        updateFromVisibleReviews(bookId);
    }

    @Transactional
    public void refresh(UUID bookId) {
        ratings.lockBook(bookId);
        updateFromVisibleReviews(bookId);
    }

    private void updateFromVisibleReviews(UUID bookId) {
        var totals = reviews.visibleRatings(bookId);
        var average = totals.count() == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(totals.sum()).divide(BigDecimal.valueOf(totals.count()), 1, RoundingMode.HALF_UP);
        ratings.updateRating(bookId, average, Math.toIntExact(totals.count()));
    }
}
