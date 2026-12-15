package com.minimydocs.auth;

import com.minimydocs.auth.AuthDtos.RegisterRequest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Luật đăng ký, đăng nhập (FR-AUTH-01, 02, 07). */
@Service
@RequiredArgsConstructor
public class AuthService {

    /** BCrypt chỉ dùng 72 byte đầu của mật khẩu. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwords;

    public User register(RegisterRequest request) {
        if (tooLong(request.password())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    Map.of("password", "Mật khẩu quá dài, tối đa 72 byte"));
        }
        if (users.existsByEmail(request.email())) {
            throw new ApiException(ErrorCode.EMAIL_EXISTS);
        }
        var user = new User();
        user.setEmail(request.email());
        user.setFullName(request.fullName());
        user.setPasswordHash(passwords.encode(request.password()));
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Hai yêu cầu cùng lúc: khóa duy nhất của email chặn cái thứ hai
            throw new ApiException(ErrorCode.EMAIL_EXISTS);
        }
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }
}
