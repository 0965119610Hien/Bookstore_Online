package com.bookstore.review.application.query;

import java.util.UUID;

public record CustomerReviewView(UUID id, short rating, String comment, String status) {}
