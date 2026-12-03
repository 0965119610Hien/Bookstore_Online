package com.bookstore.shared.domain;

import java.time.Instant;

/** Dấu hiệu chung cho mọi sự kiện miền. Mỗi sự kiện cụ thể là một record ở gốc package module phát ra nó. */
public interface DomainEvent {
    Instant occurredAt();
}
