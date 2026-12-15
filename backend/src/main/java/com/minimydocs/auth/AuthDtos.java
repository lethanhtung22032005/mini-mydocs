package com.minimydocs.auth;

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
            // Có cả chữ và số (FR-AUTH-01); (?U) để chữ có dấu cũng là chữ
            @NotBlank @Size(min = 8) @Pattern(regexp = "(?sU)(?=.*\\p{L})(?=.*\\d).*", message = "{password.weak}")
            String password) {

        public RegisterRequest {
            email = email == null ? null : email.strip();
            fullName = fullName == null ? null : fullName.strip();
        }
    }

    public record LoginRequest(@NotBlank @Size(max = 255) String email, @NotBlank String password) {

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
