package com.minimydocs.processing;

/** Lý do không xử lý được PDF; task T032 ánh xạ sang errorCode của tài liệu. */
public enum PdfFailure {
    ENCRYPTED, CORRUPT, TOO_MANY_PAGES, NO_TEXT_LAYER, TOO_MUCH_TEXT,
    /** Chưa cài hoặc không chạy được LibreOffice để đổi file Word. */
    CONVERTER_UNAVAILABLE
}
