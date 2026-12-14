package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minimydocs.MySqlTest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@SpringBootTest
class TokenServiceTest extends MySqlTest {

    @Autowired
    TokenService tokens;
    @Autowired
    UserRepository users;
    @Autowired
    RefreshTokenRepository refreshTokens;
    @Autowired
    JwtDecoder decoder;

    User user;

    @BeforeEach
    void setUp() {
        var u = new User();
        u.setEmail(UUID.randomUUID() + "@test.local");
        u.setFullName("Thử");
        u.setPasswordHash("x");
        user = users.save(u);
    }

    private static void assertUnauthorized(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void accessTokenMangUserIdVaHan15Phut() {
        var jwt = decoder.decode(tokens.accessToken(user.getId()));

        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(user.getId()));
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    }

    @Test
    void refreshTokenChiLuuHashVaHan7Ngay() {
        var raw = tokens.issueRefreshToken(user);

        var saved = refreshTokens.findAll().stream()
                .filter(t -> t.getExpiresAt().isAfter(Instant.now().plus(Duration.ofDays(6))))
                .toList();
        assertThat(saved).isNotEmpty().allSatisfy(t -> {
            assertThat(t.getTokenHash()).hasSize(64).isNotEqualTo(raw);
            assertThat(t.getExpiresAt()).isBefore(Instant.now().plus(Duration.ofDays(7)).plusSeconds(60));
        });
        assertThat(refreshTokens.findByTokenHash(raw)).isEmpty();
    }

    @Test
    void lamMoiCapTokenMoiVaThuHoiTokenCu() {
        var old = tokens.issueRefreshToken(user);

        var rotated = tokens.rotate(old);

        assertThat(rotated.userId()).isEqualTo(user.getId());
        assertThat(rotated.refreshToken()).isNotEqualTo(old);
        assertUnauthorized(() -> tokens.rotate(old));
        assertThat(tokens.rotate(rotated.refreshToken()).userId()).isEqualTo(user.getId());
    }

    @Test
    void tuChoiTokenLaTokenHetHanVaTokenDaThuHoi() {
        assertUnauthorized(() -> tokens.rotate("khong-ton-tai"));
        assertUnauthorized(() -> tokens.rotate(null));

        var revoked = tokens.issueRefreshToken(user);
        tokens.revoke(revoked);
        assertUnauthorized(() -> tokens.rotate(revoked));
        tokens.revoke(revoked);
        tokens.revoke("khong-ton-tai");
        tokens.revoke(null);

        var expired = tokens.issueRefreshToken(user);
        refreshTokens.findAll().stream()
                .filter(t -> t.getRevokedAt() == null)
                .forEach(t -> {
                    t.setExpiresAt(Instant.now().minusSeconds(1));
                    refreshTokens.save(t);
                });
        assertUnauthorized(() -> tokens.rotate(expired));
    }

    @Test
    void nhieuYeuCauCungLucChiMotCaiLamMoiDuoc() throws Exception {
        var raw = tokens.issueRefreshToken(user);
        Callable<Boolean> attempt = () -> {
            try {
                tokens.rotate(raw);
                return true;
            } catch (ApiException e) {
                return false;
            }
        };
        var attempts = new ArrayList<>(List.<Callable<Boolean>>of());
        for (int i = 0; i < 8; i++) {
            attempts.add(attempt);
        }

        try (var pool = Executors.newFixedThreadPool(8)) {
            var successes = 0;
            for (var result : pool.invokeAll(attempts)) {
                successes += result.get() ? 1 : 0;
            }
            assertThat(successes).isEqualTo(1);
        }
    }
}
