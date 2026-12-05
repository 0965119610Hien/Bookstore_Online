package com.bookstore.catalog.web.dto;

import jakarta.validation.constraints.NotNull;

public record BookVisibilityRequest(@NotNull Boolean visible) {}
