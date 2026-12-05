package com.bookstore.review.application;

import com.bookstore.review.domain.Review;
import com.bookstore.review.domain.ReviewRepository;
import com.bookstore.shared.application.AuditLogger;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewModerationService {
    private final ReviewRepository reviews;
    private final AuditLogger audit;
    private final ReviewRatingSync ratingSync;
    private final Clock clock;

    ReviewModerationService(ReviewRepository reviews, AuditLogger audit, ReviewRatingSync ratingSync, Clock clock) {
        this.reviews = reviews;
        this.audit = audit;
        this.ratingSync = ratingSync;
        this.clock = clock;
    }

    @Transactional
    public void hide(UUID id, UUID actorId, String reason) {
        var review = find(id);
        review.hide(actorId, reason, clock.instant());
        ratingSync.save(review);
        audit.log(actorId, "REVIEW_HIDDEN", "Review", id.toString(), Map.of("reason", review.hiddenReason()));
    }

    @Transactional
    public void show(UUID id, UUID actorId, String reason) {
        var review = find(id);
        review.show(reason, clock.instant());
        ratingSync.save(review);
        audit.log(actorId, "REVIEW_SHOWN", "Review", id.toString(), Map.of("reason", reason.strip()));
    }

    private Review find(UUID id) {
        return reviews.findById(id)
                .orElseThrow(() -> new DomainException("REVIEW_NOT_FOUND", "Không tìm thấy đánh giá"));
    }
}
