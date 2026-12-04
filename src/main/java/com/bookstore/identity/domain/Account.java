package com.bookstore.identity.domain;

import com.bookstore.identity.AccountRegistered;
import com.bookstore.shared.domain.AggregateRoot;
import com.bookstore.shared.domain.DomainException;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** Tài khoản đăng nhập. Một tài khoản một role; không xóa cứng, chỉ khóa. */
public class Account extends AggregateRoot {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int EMAIL_MAX = 255;
    private static final int FULL_NAME_MAX = 150;

    private final UUID id;
    private final String email;
    private final String passwordHash;
    private Role role;
    private AccountStatus status;
    private final Instant createdAt;
    private Instant updatedAt;
    private final Integer version;

    private Account(UUID id, String email, String passwordHash, Role role, AccountStatus status,
                    Instant createdAt, Instant updatedAt, Integer version) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    /** Tạo mới: kiểm tra bất biến và phát AccountRegistered (profile nghe để tạo hồ sơ với họ tên này). */
    public static Account register(UUID id, String email, String passwordHash, Role role, String fullName, Instant now) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new DomainException("ACCOUNT_PASSWORD_REQUIRED", "Thiếu mật khẩu");
        }
        if (role == null) {
            throw new DomainException("ROLE_INVALID", "Thiếu vai trò");
        }
        if (fullName == null || fullName.isBlank() || fullName.strip().length() > FULL_NAME_MAX) {
            throw new DomainException("ACCOUNT_FULL_NAME_INVALID", "Họ tên bắt buộc và tối đa " + FULL_NAME_MAX + " ký tự");
        }
        var normalized = normalizeEmail(email);
        var account = new Account(id, normalized, passwordHash, role, AccountStatus.ACTIVE, now, now, null);
        account.register(new AccountRegistered(id, normalized, fullName.strip(), now));
        return account;
    }

    /** Chỉ mapper gọi: dựng lại từ DB, không kiểm tra, không phát sự kiện. */
    public static Account restore(UUID id, String email, String passwordHash, Role role, AccountStatus status,
                                  Instant createdAt, Instant updatedAt, Integer version) {
        return new Account(id, email, passwordHash, role, status, createdAt, updatedAt, version);
    }

    /** Email lưu chữ thường, bỏ khoảng trắng hai đầu. */
    public static String normalizeEmail(String email) {
        var normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > EMAIL_MAX || !EMAIL.matcher(normalized).matches()) {
            throw new DomainException("ACCOUNT_EMAIL_INVALID", "Email không hợp lệ");
        }
        return normalized;
    }

    public void lock(Instant now) {
        if (status == AccountStatus.LOCKED) {
            throw new DomainException("ACCOUNT_ALREADY_LOCKED", "Tài khoản đã bị khóa");
        }
        status = AccountStatus.LOCKED;
        updatedAt = now;
    }

    public void unlock(Instant now) {
        if (status == AccountStatus.ACTIVE) {
            throw new DomainException("ACCOUNT_NOT_LOCKED", "Tài khoản đang hoạt động");
        }
        status = AccountStatus.ACTIVE;
        updatedAt = now;
    }

    public void changeRole(Role newRole, Instant now) {
        if (newRole == null) {
            throw new DomainException("ROLE_INVALID", "Thiếu vai trò");
        }
        if (newRole == role) {
            throw new DomainException("ACCOUNT_ROLE_UNCHANGED", "Tài khoản đã có vai trò này");
        }
        role = newRole;
        updatedAt = now;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public UUID id() { return id; }
    public String email() { return email; }
    public String passwordHash() { return passwordHash; }
    public Role role() { return role; }
    public AccountStatus status() { return status; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Integer version() { return version; }
}
