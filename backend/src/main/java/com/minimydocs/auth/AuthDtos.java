package com.minimydocs.auth;

import com.minimydocs.common.Texts;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Dữ liệu vào/ra của API xác thực. */
public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(min = 8) @Pattern(regexp = PasswordRules.LETTER_AND_DIGIT, message = "{password.weak}")
            String password) {

        public RegisterRequest {
            email = email == null ? null : email.strip();
            fullName = Texts.clean(fullName);
        }
    }

    /**
     * Email phải đúng định dạng (có "@"): khóa đếm lần thử của đổi mật khẩu ("pw:{id}") không có "@"
     * nên không ai gọi tới được qua đăng nhập để khóa người khác.
     */
    public record LoginRequest(@NotBlank @Email @Size(max = 255) String email, @NotBlank String password) {

        public LoginRequest {
            email = email == null ? null : email.strip();
        }
    }

    public record TokenResponse(String accessToken, long expiresIn) {}

    public record UserResponse(long id, String email, String fullName, boolean hasAvatar) {

        static UserResponse of(User user) {
            return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getAvatarPath() != null);
        }
    }
}
