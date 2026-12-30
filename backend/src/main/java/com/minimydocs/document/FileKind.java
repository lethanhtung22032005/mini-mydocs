package com.minimydocs.document;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Loại file nhận vào. Xem và xử lý luôn bằng PDF: file Word được đổi sang PDF và cất cạnh file gốc
 * ({@link #viewPath}); tải về thì trả file gốc.
 */
public enum FileKind {
    PDF("pdf", "application/pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    DOC("doc", "application/msword");

    private final String extension;
    private final String contentType;

    FileKind(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    public boolean isWord() {
        return this != PDF;
    }

    /** Theo đuôi của tên file hoặc đường dẫn lưu trữ. */
    public static Optional<FileKind> of(String name) {
        var lower = name.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(k -> lower.endsWith("." + k.extension)).findFirst();
    }

    /** Đường dẫn của bản PDF scan đã thêm lớp chữ nhận dạng được. */
    public static String ocrPath(String storagePath) {
        return storagePath + ".ocr.pdf";
    }

    /** Đường dẫn của bản PDF dùng để xem và trích chữ. */
    public static String viewPath(String storagePath) {
        return storagePath.endsWith(".pdf") ? storagePath : storagePath + ".pdf";
    }
}
