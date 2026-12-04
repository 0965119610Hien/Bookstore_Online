package com.bookstore.identity.application;

import java.time.Instant;
import java.util.UUID;

/** Cổng cấp access token (JWT). */
public interface AccessTokenIssuer {
    String issue(UUID accountId, String role, Instant now);
}
