package com.bookstore.review.domain;

import com.bookstore.shared.domain.DomainException;
import java.time.Instant;
import java.util.UUID;

public final class Review {
    private final UUID id;
    private final UUID bookId;
    private final UUID userId;
    private final UUID orderLineId;
    private final Instant createdAt;
    private final Integer version;
    private short rating;
    private String comment;
    private ReviewStatus status;
    private UUID hiddenBy;
    private String hiddenReason;
    private Instant hiddenAt;
    private Instant updatedAt;

    private Review(UUID id, UUID bookId, UUID userId, UUID orderLineId, short rating,
                   String comment, ReviewStatus status, UUID hiddenBy, String hiddenReason,
                   Instant hiddenAt, Instant createdAt, Instant updatedAt, Integer version) {
        this.id = id;
        this.bookId = bookId;
        this.userId = userId;
        this.orderLineId = orderLineId;
        this.rating = rating;
        this.comment = comment;
        this.status = status;
        this.hiddenBy = hiddenBy;
        this.hiddenReason = hiddenReason;
        this.hiddenAt = hiddenAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Review create(UUID id, UUID bookId, UUID userId, UUID orderLineId,
                                int rating, String comment, Instant now) {
        return new Review(id, bookId, userId, orderLineId, validRating(rating), normalizeComment(comment),
                ReviewStatus.VISIBLE, null, null, null, now, now, null);
    }

    public static Review restore(UUID id, UUID bookId, UUID userId, UUID orderLineId, short rating,
                                 String comment, ReviewStatus status, UUID hiddenBy, String hiddenReason,
                                 Instant hiddenAt, Instant createdAt, Instant updatedAt, Integer version) {
        return new Review(id, bookId, userId, orderLineId, rating, comment, status, hiddenBy,
                hiddenReason, hiddenAt, createdAt, updatedAt, version);
    }

    public void edit(int rating, String comment, Instant now) {
        this.rating = validRating(rating);
        this.comment = normalizeComment(comment);
        this.updatedAt = now;
    }

    public void hide(UUID actorId, String reason, Instant now) {
        requireStatus(ReviewStatus.VISIBLE);
        this.hiddenReason = validReason(reason);
        this.hiddenBy = actorId;
        this.hiddenAt = now;
        this.status = ReviewStatus.HIDDEN;
        this.updatedAt = now;
    }

    public void show(String reason, Instant now) {
        requireStatus(ReviewStatus.HIDDEN);
        validReason(reason);
        this.hiddenBy = null;
        this.hiddenReason = null;
        this.hiddenAt = null;
        this.status = ReviewStatus.VISIBLE;
        this.updatedAt = now;
    }

    private void requireStatus(ReviewStatus expected) {
        if (status != expected) {
            throw new DomainException("REVIEW_INVALID_TRANSITION", "Đánh giá đã ở trạng thái này");
        }
    }

    private static short validRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw new DomainException("REVIEW_INVALID_RATING", "Điểm đánh giá phải từ 1 đến 5");
        }
        return (short) rating;
    }

    private static String normalizeComment(String comment) {
        return comment == null || comment.isBlank() ? null : comment.strip();
    }

    private static String validReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new DomainException("REVIEW_INVALID_REASON", "Lý do phải có từ 1 đến 500 ký tự");
        }
        return reason.strip();
    }

    public UUID id() { return id; }
    public UUID bookId() { return bookId; }
    public UUID userId() { return userId; }
    public UUID orderLineId() { return orderLineId; }
    public short rating() { return rating; }
    public String comment() { return comment; }
    public ReviewStatus status() { return status; }
    public UUID hiddenBy() { return hiddenBy; }
    public String hiddenReason() { return hiddenReason; }
    public Instant hiddenAt() { return hiddenAt; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Integer version() { return version; }
}
