package com.minimydocs.document;

import com.minimydocs.common.Texts;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.tag.Tag;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Dữ liệu ra của API tài liệu. Không có storagePath hay SHA-256: không lộ nội bộ lưu trữ. */
public final class DocumentDtos {

    private DocumentDtos() {}

    public record CategoryRef(long id, String name, String color) {}

    public record TagRef(long id, String name) {}

    public record DocumentResponse(long id, String title, String originalName, CategoryRef category,
            Integer pageCount, long sizeBytes, DocumentStatus status, String errorCode, String errorMessage,
            Instant createdAt, boolean favorite, List<TagRef> tags, boolean ocr) {

        static DocumentResponse of(Document d) {
            var c = d.getCategory();
            return new DocumentResponse(d.getId(), d.getTitle(), d.getOriginalName(),
                    c == null ? null : new CategoryRef(c.getId(), c.getName(), c.getColor()),
                    d.getPageCount(), d.getSizeBytes(), d.getStatus(), d.getErrorCode(), d.getErrorMessage(),
                    d.getCreatedAt(), d.isFavorite(), tagsOf(d), d.isOcr());
        }

        private static List<TagRef> tagsOf(Document d) {
            var order = Collator.getInstance(Locale.of("vi"));
            return d.getTags().stream().sorted(Comparator.comparing(Tag::getName, order))
                    .map(t -> new TagRef(t.getId(), t.getName())).toList();
        }
    }

    public record DocumentPage(List<DocumentResponse> items, int page, int size, long totalItems, int totalPages) {}

    /**
     * Nội dung PATCH: trường không gửi thì giữ nguyên; `categoryId: null` là bỏ danh mục; `tags` thay toàn bộ tag cũ.
     * favorite và tags là null khi không gửi.
     * Đọc từ JsonNode để phân biệt "không gửi" với "null".
     */
    public record DocumentPatch(String title, boolean categoryPresent, Long categoryId, Boolean favorite,
            List<String> tags) {

        static final int MAX_TITLE = 255;
        static final int MAX_TAGS = 10;
        static final int MAX_TAG_NAME = 30;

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
            Boolean favorite = null;
            if (body.has("favorite")) {
                if (!body.get("favorite").isBoolean()) {
                    throw invalid("favorite");
                }
                favorite = body.get("favorite").booleanValue();
            }
            return new DocumentPatch(title, present, categoryId, favorite,
                    body.has("tags") ? parseTags(body.get("tags")) : null);
        }

        private static List<String> parseTags(JsonNode node) {
            if (!node.isArray() || node.size() > MAX_TAGS) {
                throw invalid("tags");
            }
            var names = new ArrayList<String>();
            for (var item : node) {
                // NFC: cùng một tên gõ từ macOS (dấu rời) và Windows phải là một chuỗi
                var name = item.isTextual()
                        ? Normalizer.normalize(Texts.clean(item.asText()), Normalizer.Form.NFC).replaceAll("\\s+", " ")
                        : "";
                // dấu phẩy là dấu ngăn cách các tag trên giao diện
                if (name.isEmpty() || name.contains(",") || name.codePointCount(0, name.length()) > MAX_TAG_NAME) {
                    throw invalid("tags");
                }
                names.add(name);
            }
            return names;
        }

        private static ApiException invalid(String field) {
            return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("parameter", field));
        }
    }

    /** File PDF gốc kèm tên để đặt Content-Disposition. */
    public record StoredFile(String name, String contentType, org.springframework.core.io.Resource resource) {}
}
