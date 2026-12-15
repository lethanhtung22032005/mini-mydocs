package com.minimydocs.document;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload PDF (FR-UPL-02..05). Thứ tự kiểm tra: loại file, kích thước, danh mục, hạn mức, trùng.
 * Cố ý không dùng @Transactional ngoài: ghi file trước, bản ghi sau, lỗi DB thì xóa file vừa ghi.
 * Hai upload song song cùng chạm hạn mức có thể vượt nhẹ (chấp nhận được ở quy mô cá nhân).
 */
@Service
public class DocumentService {

    static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 255;
    private static final String EXTENSION = ".pdf";
    private static final byte[] PDF_MAGIC = "%PDF".getBytes(StandardCharsets.US_ASCII);

    private final DocumentRepository documents;
    private final UserRepository users;
    private final OwnershipService ownership;
    private final StorageService storage;
    private final long quotaBytes;

    DocumentService(DocumentRepository documents, UserRepository users, OwnershipService ownership,
            StorageService storage, @Value("${app.storage.quota-bytes}") long quotaBytes) {
        this.documents = documents;
        this.users = users;
        this.ownership = ownership;
        this.storage = storage;
        this.quotaBytes = quotaBytes;
    }

    public Document upload(long userId, MultipartFile file, Long categoryId, boolean allowDuplicate) {
        var name = cleanName(file.getOriginalFilename());
        if (!name.toLowerCase(Locale.ROOT).endsWith(EXTENSION) || !startsWithPdfMagic(file)) {
            throw new ApiException(ErrorCode.INVALID_FILE_TYPE);
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE);
        }
        var category = categoryId == null ? null : ownership.category(categoryId, userId);
        var used = documents.tongDungLuong(userId);
        if (used + file.getSize() > quotaBytes) {
            throw new ApiException(ErrorCode.STORAGE_QUOTA_EXCEEDED,
                    Map.of("usedBytes", used, "quotaBytes", quotaBytes, "fileBytes", file.getSize()));
        }
        var checksum = sha256(file);
        if (!allowDuplicate) {
            documents.findFirstByUserIdAndChecksumSha256(userId, checksum).ifPresent(existing -> {
                throw new ApiException(ErrorCode.DUPLICATE_DOCUMENT,
                        Map.of("documentId", existing.getId(), "title", existing.getTitle()));
            });
        }

        var base = name.substring(0, name.length() - EXTENSION.length()).strip();
        var document = new Document();
        document.setUser(users.getReferenceById(userId));
        document.setCategory(category);
        document.setTitle(base.isEmpty() ? "Tài liệu" : base);
        document.setOriginalName(name);
        document.setSizeBytes(file.getSize());
        document.setChecksumSha256(checksum);
        document.setStoragePath(store(userId, file));
        try {
            return documents.save(document);
        } catch (RuntimeException e) {
            storage.delete(document.getStoragePath());
            throw e;
        }
    }

    private String store(long userId, MultipartFile file) {
        try (var in = file.getInputStream()) {
            return storage.store(userId, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean startsWithPdfMagic(MultipartFile file) {
        try (var in = file.getInputStream()) {
            return java.util.Arrays.equals(in.readNBytes(PDF_MAGIC.length), PDF_MAGIC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(MultipartFile file) {
        try (var in = file.getInputStream()) {
            var digest = MessageDigest.getInstance("SHA-256");
            var buffer = new byte[8192];
            for (var n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Tên file do client gửi: bỏ ký tự điều khiển và ký tự định dạng (đảo chiều chữ U+202E...), bỏ phần thư mục,
     * cắt còn tối đa 255 ký tự mà vẫn giữ đuôi. Tên chỉ để hiển thị, không bao giờ dùng làm đường dẫn.
     */
    static String cleanName(String raw) {
        if (raw == null) {
            return "";
        }
        var name = raw.replaceAll("[\\p{Cc}\\p{Cf}]", "");
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).strip();
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }
        var end = MAX_NAME_LENGTH - EXTENSION.length();
        if (Character.isHighSurrogate(name.charAt(end - 1))) {
            end--;
        }
        return name.substring(0, end) + name.substring(name.length() - EXTENSION.length());
    }
}
