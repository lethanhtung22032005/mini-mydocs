package com.minimydocs.document;

import java.time.Instant;
import java.util.List;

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
}
