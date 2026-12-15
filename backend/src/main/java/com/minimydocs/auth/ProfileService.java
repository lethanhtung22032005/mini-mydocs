package com.minimydocs.auth;

import com.minimydocs.auth.ProfileDtos.ChangePasswordRequest;
import com.minimydocs.auth.ProfileDtos.ProfileResponse;
import com.minimydocs.auth.ProfileDtos.UpdateProfileRequest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.StorageService;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Hồ sơ và cài đặt (FR-PRF-01..04). Các hàm ở đây cố ý không dùng @Transactional ngoài:
 * bộ đếm sai mật khẩu phải commit ngay cả khi yêu cầu bị từ chối.
 */
@Service
public class ProfileService {

    static final int MAX_AVATAR_BYTES = 2 * 1024 * 1024;

    public record Avatar(Resource content, MediaType type) {}

    private final UserRepository users;
    private final DocumentRepository documents;
    private final PasswordEncoder passwords;
    private final LoginAttemptService attempts;
    private final TokenService tokens;
    private final StorageService storage;
    private final long quotaBytes;

    ProfileService(UserRepository users, DocumentRepository documents, PasswordEncoder passwords,
            LoginAttemptService attempts, TokenService tokens, StorageService storage,
            @Value("${app.storage.quota-bytes}") long quotaBytes) {
        this.users = users;
        this.documents = documents;
        this.passwords = passwords;
        this.attempts = attempts;
        this.tokens = tokens;
        this.storage = storage;
        this.quotaBytes = quotaBytes;
    }

    public ProfileResponse get(long userId) {
        return response(user(userId));
    }

    public ProfileResponse update(long userId, UpdateProfileRequest request) {
        var user = user(userId);
        if (request.fullName() != null) {
            user.setFullName(request.fullName());
        }
        if (request.aiLanguage() != null) {
            user.setAiLanguage(request.aiLanguage());
        }
        return response(users.save(user));
    }

    /** `currentRefreshToken` là cookie của phiên đang dùng; phiên đó được giữ, các phiên khác bị thu hồi. */
    public void changePassword(long userId, ChangePasswordRequest request, String currentRefreshToken) {
        var key = "pw:" + userId;
        if (attempts.countAndCheckLocked(key)) {
            throw new ApiException(ErrorCode.PASSWORD_ATTEMPTS_LOCKED);
        }
        var user = user(userId);
        if (PasswordRules.tooLong(request.currentPassword())
                || !passwords.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    Map.of("currentPassword", "Mật khẩu hiện tại không đúng"));
        }
        if (PasswordRules.tooLong(request.newPassword())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    Map.of("newPassword", "Mật khẩu quá dài, tối đa 72 byte"));
        }
        user.setPasswordHash(passwords.encode(request.newPassword()));
        users.save(user);
        tokens.revokeOthers(userId, currentRefreshToken);
        attempts.clear(key);
    }

    /** JPG hoặc PNG ≤ 2 MB, nhận diện bằng magic bytes. Ghi file mới, cập nhật DB rồi mới xóa file cũ. */
    public void saveAvatar(long userId, MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_AVATAR_BYTES) {
            throw invalidAvatar("Ảnh phải có nội dung và tối đa 2 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var extension = detectExtension(bytes);
        if (extension == null) {
            throw invalidAvatar("Chỉ chấp nhận ảnh JPG hoặc PNG");
        }
        var user = user(userId);
        var oldPath = user.getAvatarPath();
        var newPath = storage.store(userId, new ByteArrayInputStream(bytes), extension);
        user.setAvatarPath(newPath);
        try {
            users.save(user);
        } catch (RuntimeException e) {
            storage.delete(newPath);
            throw e;
        }
        if (oldPath != null) {
            storage.delete(oldPath);
        }
    }

    public Avatar avatar(long userId) {
        var path = user(userId).getAvatarPath();
        if (path == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        var type = path.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return new Avatar(storage.load(path), type);
    }

    private ProfileResponse response(User user) {
        return new ProfileResponse(user.getId(), user.getEmail(), user.getFullName(), user.getAvatarPath() != null,
                user.getAiLanguage(), documents.tongDungLuong(user.getId()), quotaBytes);
    }

    /** Token còn hạn nhưng tài khoản đã mất thì coi như chưa đăng nhập. */
    private User user(long userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }

    private static String detectExtension(byte[] b) {
        if (b.length >= 8 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "png";
        }
        if (b.length >= 3 && b[0] == (byte) 0xFF && b[1] == (byte) 0xD8 && b[2] == (byte) 0xFF) {
            return "jpg";
        }
        return null;
    }

    private static ApiException invalidAvatar(String reason) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("file", reason));
    }
}
