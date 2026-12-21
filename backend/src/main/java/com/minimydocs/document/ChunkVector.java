package com.minimydocs.document;

/** Vector của một chunk, không kèm nội dung: tìm kiếm toàn thư viện chỉ lấy nội dung của các đoạn được chọn. */
public record ChunkVector(Long chunkId, Long documentId, int pageNumber, float[] embedding) {}
