package com.bookstore.ordering.application;

import java.util.UUID;

public record PlacedOrder(UUID id, String orderNo, long total) {
}
