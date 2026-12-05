package com.bookstore.review.infrastructure.persistence;

import com.bookstore.review.domain.ReviewStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "review", name = "reviews")
class ReviewJpaEntity {
    @Id UUID id;
    @Column(nullable = false) UUID bookId;
    @Column(nullable = false) UUID userId;
    @Column(name = "order_item_id", nullable = false) UUID orderLineId;
    @Column(nullable = false) short rating;
    String comment;
    @Enumerated(EnumType.STRING) @Column(length = 20, nullable = false) ReviewStatus status;
    UUID hiddenBy;
    @Column(length = 500) String hiddenReason;
    Instant hiddenAt;
    @Column(nullable = false) Instant createdAt;
    @Column(nullable = false) Instant updatedAt;
    @Version Integer version;
}
