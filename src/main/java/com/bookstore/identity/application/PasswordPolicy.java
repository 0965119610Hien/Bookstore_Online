package com.bookstore.identity.application;

import com.bookstore.shared.domain.DomainException;

/** Mật khẩu: 8 đến 72 ký tự (bcrypt chỉ dùng 72 byte đầu), có ít nhất một chữ và một số. */
final class PasswordPolicy {
    static final int MIN = 8;
    static final int MAX = 72;

    private PasswordPolicy() {}

    static void check(String password) {
        boolean ok = password != null
                && password.length() >= MIN
                && password.length() <= MAX
                && password.chars().anyMatch(Character::isLetter)
                && password.chars().anyMatch(Character::isDigit);
        if (!ok) {
            throw new DomainException("PASSWORD_WEAK",
                    "Mật khẩu từ " + MIN + " đến " + MAX + " ký tự, gồm cả chữ và số");
        }
    }
}
