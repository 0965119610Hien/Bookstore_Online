package com.bookstore.ordering.application;

import java.util.UUID;

public record ShipperView(UUID id, String fullName, String email) {
}
