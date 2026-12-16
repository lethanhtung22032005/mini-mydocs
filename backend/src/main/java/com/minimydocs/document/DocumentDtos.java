package com.minimydocs.document;

import com.minimydocs.common.Texts;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.util.List;
import java.util.Map;

/** Dữ liệu ra của API tài liệu. Không có storagePath hay SHA-256: không lộ nội bộ lưu trữ. */
public final class DocumentDtos {

    private DocumentDtos() {}

    public record CategoryRef(long id, String name, String color) {}

    public record DocumentResponse(long id, String title, String originalName, CategoryRef category,
            Integer pageCount, long sizeBytes, DocumentStatus status, String errorCode, String errorMessage,
            Instant createdAt) {

        static DocumentResponse of(Document d) {
            var c = d.getCategory();
            return new DocumentResponse(d.getId(), d.getTitle(), d.getOriginalName(),
                    c == null ? null : new CategoryRef(c.getId(), c.getName(), c.getColor()),
                    d.getPageCount(), d.getSizeBytes(), d.getStatus(), d.getErrorCode(), d.getErrorMessage(),
                    d.getCreatedAt());
        }
    }

    public record DocumentPage(List<DocumentResponse> items, int page, int size, long totalItems, int totalPages) {}

    /**
     * Nội dung PATCH: trường không gửi thì giữ nguyên; `categoryId: null` là bỏ danh mục.
     * Đọc từ JsonNode để phân biệt "không gửi" với "null".
     */
    public record DocumentPatch(String title, boolean categoryPresent, Long categoryId) {

        static final int MAX_TITLE = 255;

        static DocumentPatch parse(JsonNode body) {
            if (body == null || !body.isObject()) {
                throw invalid("body");
            }
            String title = null;
            if (body.has("title")) {
                var node = body.get("title");
                if (!node.isTextual()) {
                    throw invalid("title");
                }
                title = Texts.clean(node.asText());
                if (title.isEmpty() || title.codePointCount(0, title.length()) > MAX_TITLE
                        || node.asText().strip().codePoints().anyMatch(Character::isISOControl)) {
                    throw invalid("title");
                }
            }
            Long categoryId = null;
            var present = body.has("categoryId");
            if (present && !body.get("categoryId").isNull()) {
                var node = body.get("categoryId");
                if (!node.isIntegralNumber() || !node.canConvertToLong() || node.asLong() < 0) {
                    throw invalid("categoryId");
                }
                categoryId = node.asLong();
            }
            return new DocumentPatch(title, present, categoryId);
        }

        private static ApiException invalid(String field) {
            return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("parameter", field));
        }
    }

    /** File PDF gốc kèm tên để đặt Content-Disposition. */
    public record StoredFile(String name, String contentType, org.springframework.core.io.Resource resource) {}
}
