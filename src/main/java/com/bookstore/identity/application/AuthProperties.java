package com.bookstore.identity.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình app.jwt.* trong application.yml. */
@ConfigurationProperties(prefix = "app.jwt")
public record AuthProperties(String secret, Duration accessTtl, Duration refreshTtl) {
}
