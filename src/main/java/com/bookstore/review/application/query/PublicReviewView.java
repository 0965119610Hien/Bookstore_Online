package com.bookstore.review.application.query;

import java.time.Instant;
import java.util.UUID;

public record PublicReviewView(UUID id, short rating, String comment, Instant createdAt) {}
