package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JwtConfigTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "ngan-qua", "0123456789012345678901234567890"})
    void thieuHoacNganHon32ByteThiKhongKhoiDong(String secret) {
        assertThatThrownBy(() -> new JwtConfig().jwtKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void du32ByteThiChapNhan() {
        new JwtConfig().jwtKey("01234567890123456789012345678901");
    }
}
