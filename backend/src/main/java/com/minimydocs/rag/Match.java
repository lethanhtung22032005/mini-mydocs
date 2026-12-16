package com.minimydocs.rag;

/** Đoạn liên quan tới câu hỏi, kèm số trang để trích dẫn. */
public record Match(Long chunkId, Long documentId, int pageNumber, String content, double score) {}
