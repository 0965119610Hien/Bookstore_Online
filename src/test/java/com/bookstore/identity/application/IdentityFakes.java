package com.bookstore.identity.application;

import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.AccountStatus;
import com.bookstore.identity.domain.RefreshToken;
import com.bookstore.identity.domain.RefreshTokenRepository;
import com.bookstore.identity.domain.Role;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Bản giả trong bộ nhớ của các cổng identity, dùng cho unit test tầng application. */
final class IdentityFakes {
    private IdentityFakes() {}

    static final class InMemoryAccounts implements AccountRepository {
        final Map<UUID, Account> byId = new HashMap<>();

        @Override public UUID nextId() { return UUID.randomUUID(); }
        @Override public Optional<Account> findById(UUID id) { return Optional.ofNullable(byId.get(id)); }
        @Override public Optional<Account> findByEmail(String email) {
            return byId.values().stream().filter(a -> a.email().equals(email)).findFirst();
        }
        @Override public boolean existsByEmail(String email) { return findByEmail(email).isPresent(); }
        @Override public List<Account> findByRoleAndStatus(Role role, AccountStatus status) {
            return byId.values().stream().filter(a -> a.role() == role && a.status() == status)
                    .sorted(Comparator.comparing(Account::email)).toList();
        }
        @Override public void save(Account account) { byId.put(account.id(), account); }
    }

    static final class InMemoryTokens implements RefreshTokenRepository {
        final Map<UUID, RefreshToken> byId = new HashMap<>();

        @Override public UUID nextId() { return UUID.randomUUID(); }
        @Override public Optional<RefreshToken> findByTokenHash(String hash) {
            return byId.values().stream().filter(t -> t.tokenHash().equals(hash)).findFirst();
        }
        @Override public void save(RefreshToken token) { byId.put(token.id(), token); }
        @Override public void revokeAllByAccountId(UUID accountId, Instant now) {
            byId.values().stream().filter(t -> t.accountId().equals(accountId)).forEach(t -> t.revoke(now));
        }

        long activeCount(UUID accountId) {
            return byId.values().stream().filter(t -> t.accountId().equals(accountId) && !t.isRevoked()).count();
        }
    }

    static final class FakeHasher implements PasswordHasher {
        @Override public String hash(String raw) { return "hash:" + raw; }
        @Override public boolean matches(String raw, String hash) { return hash != null && hash.equals("hash:" + raw); }
    }

    static final class FakeIssuer implements AccessTokenIssuer {
        @Override public String issue(UUID accountId, String role, Instant now) { return "jwt:" + accountId + ":" + role; }
    }
}
