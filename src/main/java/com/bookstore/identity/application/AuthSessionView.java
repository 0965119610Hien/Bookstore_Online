package com.bookstore.identity.application;

import com.bookstore.identity.application.query.AccountView;

/** Kết quả đăng nhập/refresh. `expiresInSeconds` là thời hạn của access token. */
public record AuthSessionView(String accessToken, String refreshToken, String tokenType,
                              long expiresInSeconds, AccountView account) {
}
