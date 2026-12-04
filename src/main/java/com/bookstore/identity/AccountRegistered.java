package com.bookstore.identity;

import com.bookstore.shared.domain.DomainEvent;
import java.time.Instant;
import java.util.UUID;

/** Phát khi có tài khoản mới đăng ký. Profile nghe để tạo hồ sơ với họ tên này. */
public record AccountRegistered(UUID accountId, String email, String fullName, Instant occurredAt) implements DomainEvent {
}
