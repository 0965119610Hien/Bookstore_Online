package com.bookstore.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {
    UUID nextId();

    Optional<Account> findById(UUID id);

    /** Email đã chuẩn hóa (chữ thường). */
    Optional<Account> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Sắp theo email. */
    List<Account> findByRoleAndStatus(Role role, AccountStatus status);

    void save(Account account);
}
