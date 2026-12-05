package com.bookstore.inventory.application.query;

import java.time.Instant;
import java.util.UUID;

public record MovementView(UUID id, String type, int quantity, String referenceType, String referenceId,
                           String note, UUID createdBy, Instant createdAt) {}
