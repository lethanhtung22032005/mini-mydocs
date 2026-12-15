package com.minimydocs.auth;

import com.minimydocs.auth.AuthDtos.LoginRequest;
import com.minimydocs.auth.AuthDtos.RegisterRequest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Luật đăng ký, đăng nhập (FR-AUTH-01, 02, 07). */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final LoginAttemptService attempts;
    /** Email không tồn tại vẫn phải băm, để thời gian trả lời không lộ email nào có tài khoản. */
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, LoginAttemptService attempts) {
        this.users = users;
        this.passwords = passwords;
        this.attempts = attempts;
        this.dummyHash = passwords.encode("khong-co-tai-khoan");
    }

    public User register(RegisterRequest request) {
        if (PasswordRules.tooLong(request.password())) {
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

    public User login(LoginRequest request) {
        var email = request.email();
        if (attempts.countAndCheckLocked(email)) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED);
        }
        var user = users.findByEmail(email).orElse(null);
        var hash = user == null ? dummyHash : user.getPasswordHash();
        if (PasswordRules.tooLong(request.password()) || !passwords.matches(request.password(), hash) || user == null) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        attempts.clear(email);
        return user;
    }

    /** Token còn hạn nhưng tài khoản đã mất thì coi như chưa đăng nhập. */
    public User get(long userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }
}
