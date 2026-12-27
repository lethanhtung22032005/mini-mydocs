package com.minimydocs.document;

/** Phát sau khi bản ghi tài liệu đã bị xóa (đã commit), để các phần khác dọn dữ liệu ngoài CSDL. */
public record DocumentDeletedEvent(long userId, long documentId) {}
