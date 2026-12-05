package com.bookstore.review.application.query;

import java.time.Instant;
import java.util.UUID;

public record StaffReviewView(UUID id, UUID bookId, UUID userId, UUID orderLineId, short rating,
                              String comment, String status, UUID hiddenBy, String hiddenReason,
                              Instant hiddenAt, Instant createdAt, Instant updatedAt) {}
