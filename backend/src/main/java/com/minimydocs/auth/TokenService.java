package com.minimydocs.auth;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Access token là JWT không lưu; refresh token là chuỗi ngẫu nhiên, DB chỉ giữ SHA-256. */
@Service
public class TokenService {

    public record Rotated(long userId, String refreshToken) {}

    private final SecureRandom random = new SecureRandom();
    private final JwtEncoder encoder;
    private final RefreshTokenRepository refreshTokens;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    TokenService(JwtEncoder encoder, RefreshTokenRepository refreshTokens,
            @Value("${app.security.access-token-ttl}") Duration accessTtl,
            @Value("${app.security.refresh-token-ttl}") Duration refreshTtl) {
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    /** Subject của token là userId. */
    public String accessToken(long userId) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .issuedAt(now)
                .expiresAt(now.plus(accessTtl))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @Transactional
    public String issueRefreshToken(User user) {
        var bytes = new byte[32];
        random.nextBytes(bytes);
        var raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(refreshTtl));
        refreshTokens.save(token);
        return raw;
    }

    /** Thu hồi token đang dùng và cấp token mới (FR-AUTH-03). Token không dùng được thì 401. */
    @Transactional
    public Rotated rotate(String refreshToken) {
        var current = find(refreshToken)
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                // Cập nhật có điều kiện: hai yêu cầu cùng lúc thì chỉ một cái thu hồi được
                .filter(t -> refreshTokens.revokeIfActive(t.getId(), Instant.now()) == 1)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var user = current.getUser();
        return new Rotated(user.getId(), issueRefreshToken(user));
    }

    /** Đăng xuất (FR-AUTH-04). Token lạ hoặc đã thu hồi thì bỏ qua. */
    @Transactional
    public void revoke(String refreshToken) {
        find(refreshToken).ifPresent(t -> refreshTokens.revokeIfActive(t.getId(), Instant.now()));
    }

    /** Đổi mật khẩu: thu hồi mọi phiên khác, giữ phiên có refresh token `keep` (null thì thu hồi hết). */
    @Transactional
    public void revokeOthers(long userId, String keep) {
        refreshTokens.revokeAllExcept(userId, keep == null ? "" : hash(keep), Instant.now());
    }

    private Optional<RefreshToken> find(String refreshToken) {
        return refreshToken == null ? Optional.empty() : refreshTokens.findByTokenHash(hash(refreshToken));
    }

    private static String hash(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
