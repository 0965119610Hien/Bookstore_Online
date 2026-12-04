package com.bookstore.identity.application.query;

import com.bookstore.identity.domain.Account;
import java.time.Instant;
import java.util.UUID;

public record AccountView(UUID id, String email, String role, String status, Instant createdAt, Instant updatedAt) {

    public static AccountView from(Account a) {
        return new AccountView(a.id(), a.email(), a.role().name(), a.status().name(), a.createdAt(), a.updatedAt());
    }
}
