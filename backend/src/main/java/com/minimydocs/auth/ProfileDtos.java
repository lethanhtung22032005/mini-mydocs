package com.minimydocs.auth;

import com.minimydocs.ai.AiLanguage;
import com.minimydocs.common.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Dữ liệu vào/ra của API hồ sơ. */
public final class ProfileDtos {

    private ProfileDtos() {}

    public record ProfileResponse(long id, String email, String fullName, boolean hasAvatar, String aiLanguage,
            long usedBytes, long quotaBytes) {}

    /** Trường nào null thì giữ nguyên. Email không sửa được nên không có ở đây. */
    public record UpdateProfileRequest(
            @Size(max = 100) @Pattern(regexp = "(?s).*\\S.*", message = "Không được để trống") String fullName,
            @Pattern(regexp = AiLanguage.CODES, message = "Chỉ chấp nhận vi, en hoặc ja") String aiLanguage) {

        public UpdateProfileRequest {
            fullName = Texts.clean(fullName);
        }
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8) @Pattern(regexp = PasswordRules.LETTER_AND_DIGIT, message = "{password.weak}")
            String newPassword) {}
}
