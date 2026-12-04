package com.bookstore.identity.application;

/** Cổng băm mật khẩu; infrastructure cài bằng bcrypt. */
public interface PasswordHasher {
    String hash(String rawPassword);

    /** hash == null (không có tài khoản) vẫn tốn thời gian như bình thường, luôn trả false. */
    boolean matches(String rawPassword, String hash);
}
