package com.minimydocs.rag;

import java.util.List;

/** Tách giao diện để sau này đổi được sang kho vector khác. */
public interface RetrievalService {
    List<Match> retrieve(long userId, long documentId, String question);

    /** Trên nhiều tài liệu, mỗi tài liệu góp tối đa 3 đoạn để một tài liệu không chiếm hết (FR-RET-06). */
    List<Match> retrieve(long userId, List<Long> documentIds, String question);
}
