package com.minimydocs.processing;

/** Mã lỗi lưu vào documents.error_code và thông báo cho người dùng. */
enum ProcessingError {
    NO_TEXT_LAYER("PDF này là bản scan (không có lớp chữ), hiện chưa được hỗ trợ."),
    OCR_TOO_MANY_PAGES("Bản scan dài quá 50 trang nên chưa nhận dạng chữ được. Hãy tách file rồi tải lại."),
    OCR_UNAVAILABLE("Máy chủ chưa nhận dạng được chữ trong bản scan. Hãy bấm “Xử lý lại” sau."),
    OCR_FAILED("Không nhận dạng được chữ trong bản scan này. Hãy quét lại với độ phân giải 300 dpi rồi tải lên."),
    ENCRYPTED("File được bảo vệ bằng mật khẩu. Hãy bỏ mật khẩu rồi tải lại."),
    CORRUPTED("File bị hỏng nên không đọc được. Hãy kiểm tra file rồi tải lại."),
    EMPTY_DOCUMENT("Tài liệu không có chữ để đọc."),
    CONVERTER_UNAVAILABLE("Máy chủ chưa đọc được file Word. Hãy bấm “Xử lý lại” sau, hoặc tải lên bản PDF."),
    TOO_MANY_PAGES("Tài liệu vượt quá 300 trang. Hãy tách file rồi tải lại."),
    TOO_MUCH_TEXT("Tài liệu chứa quá nhiều chữ để xử lý. Hãy tách file rồi tải lại."),
    AI_UNAVAILABLE("Chức năng AI đang không khả dụng nên tài liệu chưa xử lý xong. Hãy bấm “Xử lý lại” sau."),
    INTERRUPTED("Việc xử lý bị gián đoạn. Hãy bấm “Xử lý lại”."),
    INTERNAL("Hệ thống gặp lỗi khi xử lý tài liệu. Hãy bấm “Xử lý lại” sau.");

    private final String message;

    ProcessingError(String message) {
        this.message = message;
    }

    String message() {
        return message;
    }

    static ProcessingError of(PdfFailure failure) {
        return switch (failure) {
            case ENCRYPTED -> ENCRYPTED;
            case CORRUPT -> CORRUPTED;
            case TOO_MANY_PAGES -> TOO_MANY_PAGES;
            case NO_TEXT_LAYER -> NO_TEXT_LAYER;
            case TOO_MUCH_TEXT -> TOO_MUCH_TEXT;
            case CONVERTER_UNAVAILABLE -> CONVERTER_UNAVAILABLE;
        };
    }
}
