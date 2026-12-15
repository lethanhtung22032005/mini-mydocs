package com.minimydocs.auth;

import java.nio.charset.StandardCharsets;

/** Luật mật khẩu dùng chung cho đăng ký và đổi mật khẩu (FR-AUTH-01). */
final class PasswordRules {

    /** Có cả chữ và số; (?U) để chữ có dấu cũng là chữ. */
    static final String LETTER_AND_DIGIT = "(?sU)(?=.*\\p{L})(?=.*\\d).*";

    /** BCrypt chỉ dùng 72 byte đầu của mật khẩu. */
    private static final int MAX_BYTES = 72;

    private PasswordRules() {}

    static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }
}
