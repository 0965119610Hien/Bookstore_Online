package com.bookstore.identity.application;

import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.RefreshTokenRepository;
import com.bookstore.identity.domain.Role;
import com.bookstore.shared.application.AuditLogger;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Việc của Admin trên tài khoản đã có. Không có "xóa": tài khoản chỉ bị khóa.
 * Admin không được tự khóa hoặc tự đổi role của mình (tránh hệ thống không còn Admin).
 */
@Service
public class AccountAdminService {
    private static final int REASON_MAX = 500;

    private final AccountRepository accounts;
    private final RefreshTokenRepository tokens;
    private final AuditLogger audit;
    private final Clock clock;

    public AccountAdminService(AccountRepository accounts, RefreshTokenRepository tokens,
                               AuditLogger audit, Clock clock) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AccountView get(UUID accountId) {
        return AccountView.from(load(accountId));
    }

    public AccountView lock(UUID actorId, UUID accountId) {
        return lock(actorId, accountId, null);
    }

    /**
     * Khóa tài khoản và thu hồi mọi refresh token (access token hiện có tự hết hạn sau tối đa 15 phút).
     * `reason` (không bắt buộc, tối đa 500 ký tự) được ghi vào nhật ký thao tác.
     */
    @Transactional
    public AccountView lock(UUID actorId, UUID accountId, String reason) {
        rejectSelf(actorId, accountId);
        var cleanReason = reason == null || reason.isBlank() ? null : reason.strip();
        if (cleanReason != null && cleanReason.length() > REASON_MAX) {
            throw new DomainException("ACCOUNT_LOCK_REASON_INVALID", "Lý do tối đa " + REASON_MAX + " ký tự");
        }
        var account = load(accountId);
        var now = clock.instant();
        account.lock(now);
        accounts.save(account);
        tokens.revokeAllByAccountId(accountId, now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("email", account.email());
        if (cleanReason != null) {
            payload.put("reason", cleanReason);
        }
        audit.log(actorId, "ACCOUNT_LOCKED", "Account", accountId.toString(), payload);
        return AccountView.from(account);
    }

    @Transactional
    public AccountView unlock(UUID actorId, UUID accountId) {
        rejectSelf(actorId, accountId);
        var account = load(accountId);
        account.unlock(clock.instant());
        accounts.save(account);
        audit.log(actorId, "ACCOUNT_UNLOCKED", "Account", accountId.toString(), Map.of("email", account.email()));
        return AccountView.from(account);
    }

    /** Đổi role và thu hồi refresh token, buộc đăng nhập lại để token mang role mới. */
    @Transactional
    public AccountView changeRole(UUID actorId, UUID accountId, String newRole) {
        rejectSelf(actorId, accountId);
        var role = Role.parse(newRole);
        var account = load(accountId);
        var oldRole = account.role();
        var now = clock.instant();
        account.changeRole(role, now);
        accounts.save(account);
        tokens.revokeAllByAccountId(accountId, now);
        audit.log(actorId, "ROLE_CHANGED", "Account", accountId.toString(),
                Map.of("email", account.email(), "from", oldRole.name(), "to", role.name()));
        return AccountView.from(account);
    }

    private Account load(UUID accountId) {
        return accounts.findById(accountId)
                .orElseThrow(() -> new DomainException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản"));
    }

    private static void rejectSelf(UUID actorId, UUID accountId) {
        if (accountId.equals(actorId)) {
            throw new DomainException("ACCOUNT_SELF_MODIFY", "Không thể khóa hoặc đổi vai trò của chính mình");
        }
    }
}
