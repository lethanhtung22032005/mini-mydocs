package com.minimydocs.document;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.Texts;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentDtos.DocumentPage;
import com.minimydocs.document.DocumentDtos.DocumentPatch;
import com.minimydocs.document.DocumentDtos.StoredFile;
import com.minimydocs.document.DocumentDtos.DocumentResponse;
import com.minimydocs.processing.DocumentProcessor;
import com.minimydocs.tag.TagService;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload PDF (FR-UPL-02..05). Thứ tự kiểm tra: loại file, kích thước, danh mục, rồi (trong một transaction đã khóa
 * dòng người dùng) hạn mức và trùng. File ghi trong transaction; lỗi ở bất kỳ bước nào thì xóa file vừa ghi.
 */
@Slf4j
@Service
public class DocumentService {
    private final ApplicationEventPublisher events;

    static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_REPROCESS_PER_HOUR = 3;
    private static final byte[] PDF_MAGIC = "%PDF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};
    private static final byte[] OLE_MAGIC = HexFormat.of().parseHex("d0cf11e0a1b11ae1");

    private final DocumentRepository documents;
    private final UserRepository users;
    private final OwnershipService ownership;
    private final StorageService storage;
    private final TransactionTemplate transaction;
    private final long quotaBytes;
    private final DocumentChunkRepository chunks;
    private final DocumentProcessor processor;
    private final EntityManager entityManager;
    private final TagService tags;

    DocumentService(DocumentRepository documents, UserRepository users, OwnershipService ownership,
            StorageService storage, TransactionTemplate transaction,
            @Value("${app.storage.quota-bytes}") long quotaBytes, DocumentChunkRepository chunks,
            DocumentProcessor processor, EntityManager entityManager, ApplicationEventPublisher events, TagService tags) {
        this.tags = tags;
        this.events = events;
        this.chunks = chunks;
        this.processor = processor;
        this.entityManager = entityManager;
        this.transaction = transaction;
        this.documents = documents;
        this.users = users;
        this.ownership = ownership;
        this.storage = storage;
        this.quotaBytes = quotaBytes;
    }

    /** 5 tài liệu tải lên gần nhất cho trang tổng quan (FR-DSH-03). */
    @Transactional(readOnly = true)
    public java.util.List<DocumentResponse> recent(long userId) {
        return list(userId, DocumentQuery.parse(null, null, null, null, null, null, "5", null)).items();
    }

    @Transactional(readOnly = true)
    public DocumentPage list(long userId, DocumentQuery query) {
        var result = documents.findAll(query.specification(userId), query.pageable());
        return new DocumentPage(result.map(DocumentResponse::of).getContent(), query.page(), query.size(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public DocumentResponse show(long userId, long id) {
        return DocumentResponse.of(ownership.document(id, userId));
    }

    /** Thiếu file trên đĩa thì StorageService.load ném NOT_FOUND (không lộ đường dẫn). */
    @Transactional(readOnly = true)
    public StoredFile file(long userId, long id, boolean original) {
        var document = ownership.document(id, userId);
        var path = document.getStoragePath();
        var kind = FileKind.of(path).orElse(FileKind.PDF);
        if (!original && document.isOcr()) {
            return new StoredFile(document.getTitle() + ".pdf", FileKind.PDF.contentType(),
                    storage.load(FileKind.ocrPath(path)));
        }
        if (original || !kind.isWord()) {
            return new StoredFile(document.getOriginalName(), kind.contentType(), storage.load(path));
        }
        // file Word chưa đổi xong (hoặc đổi lỗi) thì chưa có gì để xem: NOT_FOUND
        return new StoredFile(document.getTitle() + ".pdf", FileKind.PDF.contentType(),
                storage.load(FileKind.viewPath(path)));
    }

    @Transactional
    public DocumentResponse update(long userId, long id, DocumentPatch patch) {
        // Khóa người dùng như xóa tài liệu/danh mục: sửa không đua với xóa (kẻo UPDATE 0 dòng hay vi phạm khóa ngoại)
        var owner = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var document = ownership.document(id, userId);
        if (patch.categoryPresent()) {
            document.setCategory(patch.categoryId() == null ? null : ownership.category(patch.categoryId(), userId));
        }
        if (patch.title() != null) {
            document.setTitle(patch.title());
        }
        if (patch.favorite() != null) {
            document.setFavorite(patch.favorite());
        }
        if (patch.tags() != null) {
            var wanted = tags.resolve(owner, patch.tags(), document.getTags());
            document.getTags().retainAll(wanted);
            document.getTags().addAll(wanted);
        }
        var saved = documents.saveAndFlush(document);
        if (patch.tags() != null) {
            tags.removeUnused(userId);
        }
        return DocumentResponse.of(saved);
    }

    /**
     * Xóa bản ghi (khóa ngoại CASCADE xóa chunk, tóm tắt, chat, trích dẫn) rồi mới xóa file sau khi commit.
     * File xóa lỗi chỉ ghi cảnh báo: dữ liệu đã mất và dung lượng tính theo bản ghi.
     */
    public void delete(long userId, long id) {
        var storedPath = transaction.execute(status -> {
            users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            var document = ownership.document(id, userId);
            documents.delete(document);
            documents.flush();
            tags.removeUnused(userId);
            return document.getStoragePath();
        });
        try {
            storage.delete(storedPath);
            var view = FileKind.viewPath(storedPath);
            if (!view.equals(storedPath)) storage.delete(view);
            storage.delete(FileKind.ocrPath(storedPath));
        } catch (RuntimeException e) {
            log.warn("Không xóa được file của tài liệu {} sau khi đã xóa bản ghi", id);
        }
        events.publishEvent(new DocumentDeletedEvent(userId, id));
    }

    /**
     * FAILED/READY → PROCESSING (FR-PRC-06), tối đa 3 lần mỗi giờ cho một tài liệu. Chunk cũ bị xóa ngay; tác vụ nền
     * chỉ được đưa vào hàng đợi sau khi commit.
     */
    public DocumentResponse reprocess(long userId, long id) {
        var response = transaction.execute(status -> {
            users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            ownership.document(id, userId);
            var document = documents.lockById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
            // đọc lại dưới khóa dòng: tác vụ nền có thể vừa đổi trạng thái
            entityManager.refresh(document);
            if (document.getStatus() != DocumentStatus.READY && document.getStatus() != DocumentStatus.FAILED) {
                throw new ApiException(ErrorCode.INVALID_STATUS_TRANSITION);
            }
            var now = Instant.now();
            var start = document.getReprocessWindowStart();
            if (start == null || start.isBefore(now.minus(1, ChronoUnit.HOURS))) {
                document.setReprocessWindowStart(now);
                document.setReprocessCount(0);
            }
            if (document.getReprocessCount() >= MAX_REPROCESS_PER_HOUR) {
                throw new ApiException(ErrorCode.REPROCESS_LIMIT);
            }
            document.setReprocessCount(document.getReprocessCount() + 1);
            document.setStatus(DocumentStatus.PROCESSING);
            document.setProcessingStartedAt(now);
            document.setProcessedAt(null);
            document.setErrorCode(null);
            document.setErrorMessage(null);
            chunks.deleteByDocumentId(id);
            return DocumentResponse.of(documents.saveAndFlush(document));
        });
        processor.submitClaimed(id);
        return response;
    }

    public Document upload(long userId, MultipartFile file, Long categoryId, boolean allowDuplicate) {
        var name = cleanName(file.getOriginalFilename());
        var kind = FileKind.of(name)
                .filter(k -> contentMatches(file, k))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_FILE_TYPE));
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE);
        }
        var category = categoryId == null ? null : ownership.category(categoryId, userId);
        var checksum = sha256(file);
        var base = Texts.clean(name.substring(0, name.length() - kind.extension().length() - 1));
        var storedPath = new AtomicReference<String>();
        Document saved;
        try {
            saved = transaction.execute(status -> {
                // Khóa người dùng: hai upload song song không cùng qua kiểm tra hạn mức hay kiểm tra trùng
                var owner = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
                var used = documents.tongDungLuong(userId);
                if (used + file.getSize() > quotaBytes) {
                    throw new ApiException(ErrorCode.STORAGE_QUOTA_EXCEEDED,
                            Map.of("usedBytes", used, "quotaBytes", quotaBytes, "fileBytes", file.getSize()));
                }
                if (!allowDuplicate) {
                    documents.findFirstByUserIdAndChecksumSha256(userId, checksum).ifPresent(existing -> {
                        throw new ApiException(ErrorCode.DUPLICATE_DOCUMENT,
                                Map.of("documentId", existing.getId(), "title", existing.getTitle()));
                    });
                }
                var document = new Document();
                document.setUser(owner);
                document.setCategory(category);
                document.setTitle(base.isEmpty() ? "Tài liệu" : base);
                document.setOriginalName(name);
                document.setSizeBytes(file.getSize());
                document.setChecksumSha256(checksum);
                storedPath.set(store(userId, file, kind));
                document.setStoragePath(storedPath.get());
                return documents.saveAndFlush(document);
            });
        } catch (RuntimeException e) {
            // Rollback hoặc commit lỗi: file vừa ghi không còn bản ghi nào trỏ tới
            if (storedPath.get() != null) {
                storage.delete(storedPath.get());
            }
            throw e;
        }
        // Sau commit mới xử lý nền (FR-UPL-06); trả về ngay
        processor.submitNew(saved.getId());
        return saved;
    }

    private String store(long userId, MultipartFile file, FileKind kind) {
        try (var in = file.getInputStream()) {
            return kind == FileKind.PDF ? storage.store(userId, in) : storage.store(userId, in, kind.extension());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Đuôi file phải khớp nội dung. .docx đặt mật khẩu là file OLE2 như .doc: nhận để báo đúng lỗi khi xử lý. */
    private static boolean contentMatches(MultipartFile file, FileKind kind) {
        return switch (kind) {
            case PDF -> startsWith(file, PDF_MAGIC);
            case DOC -> startsWith(file, OLE_MAGIC);
            case DOCX -> startsWith(file, OLE_MAGIC) || startsWith(file, ZIP_MAGIC) && hasWordBody(file);
        };
    }

    private static boolean startsWith(MultipartFile file, byte[] magic) {
        try (var in = file.getInputStream()) {
            return java.util.Arrays.equals(in.readNBytes(magic.length), magic);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Chỉ đọc mục lục của zip (không giải nén), nên zip bomb không làm tốn CPU của request. */
    private static boolean hasWordBody(MultipartFile file) {
        try {
            var copy = Files.createTempFile("docx-", ".zip");
            try {
                try (var in = file.getInputStream()) {
                    Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
                }
                try (var zip = new ZipFile(copy.toFile())) {
                    return zip.getEntry("word/document.xml") != null && zip.getEntry("mimetype") == null;
                } catch (ZipException | IllegalArgumentException e) { // zip hỏng hoặc tên mục không đọc được
                    return false;
                }
            } finally {
                Files.delete(copy);
            }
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
        var dot = name.lastIndexOf('.');
        var extension = dot < 0 || name.length() - dot > 5 ? "" : name.substring(dot);
        var end = MAX_NAME_LENGTH - extension.length();
        if (Character.isHighSurrogate(name.charAt(end - 1))) {
            end--;
        }
        return name.substring(0, end) + extension;
    }
}
