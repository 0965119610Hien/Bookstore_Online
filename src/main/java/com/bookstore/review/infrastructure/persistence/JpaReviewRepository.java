package com.bookstore.review.infrastructure.persistence;

import com.bookstore.review.domain.Review;
import com.bookstore.review.domain.ReviewRepository;
import com.bookstore.review.domain.ReviewStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaReviewRepository implements ReviewRepository {
    private final ReviewJpaRepository jpa;

    JpaReviewRepository(ReviewJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }

    @Override
    public Optional<Review> findById(UUID id) {
        return jpa.findById(id).map(ReviewMapper::toDomain);
    }

    @Override
    public Optional<Review> findOwned(UUID orderLineId, UUID userId) {
        return jpa.findByOrderLineIdAndUserId(orderLineId, userId).map(ReviewMapper::toDomain);
    }

    @Override
    public void save(Review review) {
        jpa.save(ReviewMapper.toEntity(review));
    }

    @Override
    public RatingTotals visibleRatings(UUID bookId) {
        return jpa.ratingTotals(bookId, ReviewStatus.VISIBLE);
    }

    @Override
    public List<UUID> reviewedBookIds() {
        return jpa.reviewedBookIds();
    }
}
