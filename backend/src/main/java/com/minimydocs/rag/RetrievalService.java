package com.minimydocs.rag;

import java.util.List;

/** Tách giao diện để sau này đổi được sang kho vector khác. */
public interface RetrievalService {
    List<Match> retrieve(long userId, long documentId, String question);

    /** Trên nhiều tài liệu, mỗi tài liệu góp tối đa 3 đoạn để một tài liệu không chiếm hết (FR-RET-06). */
    List<Match> retrieve(long userId, List<Long> documentIds, String question);

    /** Tìm trên mọi tài liệu READY của người dùng (FR-RET-07); mỗi tài liệu tối đa 3 đoạn, tối đa {@code limit} đoạn. */
    List<Match> searchLibrary(long userId, String query, int limit);

    /** Ngữ cảnh cho phiên "Toàn bộ thư viện" (FR-CHAT-14): như {@link #searchLibrary}, lấy top-k đoạn. */
    List<Match> retrieveLibrary(long userId, String question);
}
