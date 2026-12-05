package com.bookstore.review.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRepository {
    record RatingTotals(long sum, long count) {}

    UUID nextId();
    Optional<Review> findById(UUID id);
    Optional<Review> findOwned(UUID orderLineId, UUID userId);
    void save(Review review);
    RatingTotals visibleRatings(UUID bookId);
    List<UUID> reviewedBookIds();
}
