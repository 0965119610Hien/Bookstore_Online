package com.bookstore.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "abc12", "abcdefgh", "12345678", "!!!!!!!!"})
    void rejectsWeakPasswords(String password) {
        assertThatThrownBy(() -> PasswordPolicy.check(password)).extracting("code").isEqualTo("PASSWORD_WEAK");
    }

    @Test
    void rejectsTooLongPassword() {
        assertThatThrownBy(() -> PasswordPolicy.check("a1".repeat(37))).extracting("code").isEqualTo("PASSWORD_WEAK");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abcdefg1", "Admin@123", "mật khẩu số 1"})
    void acceptsLetterAndDigit(String password) {
        assertThatCode(() -> PasswordPolicy.check(password)).doesNotThrowAnyException();
    }

    @Test
    void tokenCodecProducesUniqueUrlSafeTokensAndStableHashes() {
        var a = TokenCodec.newToken();
        var b = TokenCodec.newToken();

        assertThat(a).isNotEqualTo(b).matches("[A-Za-z0-9_-]{43}");
        assertThat(TokenCodec.hash(a)).hasSize(64).isEqualTo(TokenCodec.hash(a)).isNotEqualTo(TokenCodec.hash(b));
        assertThat(TokenCodec.hash("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
