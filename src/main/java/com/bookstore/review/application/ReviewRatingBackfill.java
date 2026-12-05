package com.bookstore.review.application;

import com.bookstore.review.domain.ReviewRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Điền điểm cho sách đã có đánh giá trước khi hai module được nối với nhau. */
@Component
class ReviewRatingBackfill implements ApplicationRunner {
    private final ReviewRepository reviews;
    private final ReviewRatingSync ratingSync;

    ReviewRatingBackfill(ReviewRepository reviews, ReviewRatingSync ratingSync) {
        this.reviews = reviews;
        this.ratingSync = ratingSync;
    }

    @Override
    public void run(ApplicationArguments args) {
        reviews.reviewedBookIds().forEach(ratingSync::refresh);
    }
}
