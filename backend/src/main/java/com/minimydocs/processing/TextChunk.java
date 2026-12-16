package com.minimydocs.processing;

/** Một đoạn văn bản đã làm sạch, nằm trọn trong một trang. */
public record TextChunk(int pageNumber, int chunkIndex, String content, int tokenCount) {}
