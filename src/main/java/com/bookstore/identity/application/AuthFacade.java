package com.bookstore.identity.application;

import com.bookstore.identity.application.query.AccountView;
import com.bookstore.identity.domain.Account;
import com.bookstore.identity.domain.AccountRepository;
import com.bookstore.identity.domain.RefreshToken;
import com.bookstore.identity.domain.RefreshTokenRepository;
import com.bookstore.shared.domain.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Điểm vào đơn giản cho xác thực: đăng nhập, refresh (xoay vòng), đăng xuất, xem tài khoản của mình. */
@Service
public class AuthFacade {
    private final AccountRepository accounts;
    private final RefreshTokenRepository tokens;
    private final PasswordHasher hasher;
    private final AccessTokenIssuer accessTokens;
    private final AuthProperties props;
    private final Clock clock;

    public AuthFacade(AccountRepository accounts, RefreshTokenRepository tokens, PasswordHasher hasher,
                      AccessTokenIssuer accessTokens, AuthProperties props, Clock clock) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.hasher = hasher;
        this.accessTokens = accessTokens;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public AuthSessionView login(String email, String password, String userAgent) {
        var account = findByEmailQuietly(email);
        // Luôn băm so khớp, kể cả khi không có tài khoản, để không lộ email nào tồn tại qua thời gian phản hồi.
        boolean passwordOk = hasher.matches(password == null ? "" : password, account == null ? null : account.passwordHash());
        if (account == null || !passwordOk) {
            throw new DomainException("AUTH_INVALID_CREDENTIALS", "Sai email hoặc mật khẩu");
        }
        if (!account.isActive()) {
            throw new DomainException("AUTH_ACCOUNT_LOCKED", "Tài khoản đã bị khóa");
        }
        return openSession(account, userAgent, clock.instant());
    }

    /**
     * Đổi refresh token lấy cặp token mới; token cũ bị thu hồi. Nếu một token đã bị thu hồi mà vẫn được
     * đem ra dùng thì coi như bị lộ: thu hồi mọi token của tài khoản. Lệnh thu hồi đó phải được lưu dù
     * request bị từ chối, nên không rollback khi gặp DomainException.
     */
    @Transactional(noRollbackFor = DomainException.class)
    public AuthSessionView refresh(String refreshToken, String userAgent) {
        var now = clock.instant();
        var token = tokens.findByTokenHash(TokenCodec.hash(refreshToken == null ? "" : refreshToken))
                .orElseThrow(AuthFacade::invalidToken);
        if (token.isRevoked()) {
            tokens.revokeAllByAccountId(token.accountId(), now);
            throw invalidToken();
        }
        if (token.isExpired(now)) {
            throw invalidToken();
        }
        var account = accounts.findById(token.accountId()).orElseThrow(AuthFacade::invalidToken);
        if (!account.isActive()) {
            throw new DomainException("AUTH_ACCOUNT_LOCKED", "Tài khoản đã bị khóa");
        }

        var raw = TokenCodec.newToken();
        var newId = tokens.nextId();
        tokens.save(RefreshToken.issue(newId, account.id(), TokenCodec.hash(raw), userAgent, now, props.refreshTtl()));
        token.rotate(newId, now);
        tokens.save(token);
        return session(account, raw, now);
    }

    /** Thu hồi refresh token được gửi lên. Token lạ hoặc đã thu hồi thì bỏ qua (đăng xuất lặp lại không lỗi). */
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        tokens.findByTokenHash(TokenCodec.hash(refreshToken)).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.revoke(clock.instant());
                tokens.save(token);
            }
        });
    }

    @Transactional(readOnly = true)
    public AccountView me(UUID accountId) {
        return accounts.findById(accountId)
                .map(AccountView::from)
                .orElseThrow(() -> new DomainException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản"));
    }

    private AuthSessionView openSession(Account account, String userAgent, Instant now) {
        var raw = TokenCodec.newToken();
        tokens.save(RefreshToken.issue(tokens.nextId(), account.id(), TokenCodec.hash(raw), userAgent, now, props.refreshTtl()));
        return session(account, raw, now);
    }

    private AuthSessionView session(Account account, String rawRefreshToken, Instant now) {
        var access = accessTokens.issue(account.id(), account.role().name(), now);
        return new AuthSessionView(access, rawRefreshToken, "Bearer", props.accessTtl().toSeconds(), AccountView.from(account));
    }

    private Account findByEmailQuietly(String email) {
        try {
            return accounts.findByEmail(Account.normalizeEmail(email)).orElse(null);
        } catch (DomainException e) {
            return null;   // email sai định dạng: cũng chỉ báo "sai thông tin đăng nhập"
        }
    }

    private static DomainException invalidToken() {
        return new DomainException("AUTH_TOKEN_INVALID", "Phiên đăng nhập không hợp lệ hoặc đã hết hạn");
    }
}
