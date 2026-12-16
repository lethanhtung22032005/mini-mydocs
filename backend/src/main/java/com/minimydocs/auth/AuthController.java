package com.minimydocs.auth;

import com.minimydocs.auth.AuthDtos.LoginRequest;
import com.minimydocs.auth.AuthDtos.RegisterRequest;
import com.minimydocs.auth.AuthDtos.TokenResponse;
import com.minimydocs.auth.AuthDtos.UserResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "refresh_token";

    private final AuthService auth;
    private final TokenService tokens;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final boolean secureCookie;

    AuthController(AuthService auth, TokenService tokens,
            @Value("${app.security.access-token-ttl}") Duration accessTtl,
            @Value("${app.security.refresh-token-ttl}") Duration refreshTtl,
            @Value("${app.security.refresh-cookie-secure}") boolean secureCookie) {
        this.auth = auth;
        this.tokens = tokens;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.of(auth.register(request));
    }

    @PostMapping("/login")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        var user = auth.login(request);
        return tokenResponse(user.getId(), tokens.issueRefreshToken(user));
    }

    @PostMapping("/refresh")
    ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        var rotated = tokens.rotate(refreshToken);
        return tokenResponse(rotated.userId(), rotated.refreshToken());
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        tokens.revoke(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO))
                .build();
    }

    @GetMapping("/me")
    UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.of(auth.get(Long.parseLong(jwt.getSubject())));
    }

    private ResponseEntity<TokenResponse> tokenResponse(long userId, String refreshToken) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refreshToken, refreshTtl))
                .body(new TokenResponse(tokens.accessToken(userId), accessTtl.toSeconds()));
    }

    /**
     * Path=/api chứ không chỉ /api/auth: đổi mật khẩu (/api/profile/password) cần cookie để giữ phiên hiện tại
     * (US-05.1). HttpOnly, và SameSite=Strict thay cho token CSRF.
     */
    private String refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api")
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
