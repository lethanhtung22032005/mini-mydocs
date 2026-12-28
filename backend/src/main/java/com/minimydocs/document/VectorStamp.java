package com.minimydocs.document;

/**
 * Dấu phiên bản vector của một tài liệu. Xử lý lại thì chunk được chèn mới với id lớn hơn, nên dấu cũ không bao giờ
 * lặp lại và vector đã cache theo dấu cũ không bị dùng nhầm.
 */
public record VectorStamp(Long documentId, Long lastChunkId, Long chunks) {}
