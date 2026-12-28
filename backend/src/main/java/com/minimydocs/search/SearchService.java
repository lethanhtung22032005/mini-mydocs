package com.minimydocs.search;

import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.Texts;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.rag.Excerpts;
import com.minimydocs.rag.RetrievalService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Tìm kiếm ngữ nghĩa trên toàn thư viện (FR-RET-07). Gọi Gemini ngoài giao dịch. */
@Service
@RequiredArgsConstructor
class SearchService {
    static final int MAX_QUERY = 500;
    static final int MAX_LIMIT = 20;
    static final int DEFAULT_LIMIT = 10;
    private static final int SNIPPET = 300;

    private final RetrievalService retrieval;
    private final DocumentRepository documents;
    private final SearchLimiter limiter;

    record Hit(long documentId, String title, int pageNumber, String snippet, double score) {}

    record Result(String query, List<Hit> results) {}

    Result search(long userId, String rawQuery, Integer rawLimit) {
        var query = Texts.clean(rawQuery);
        if (query == null || query.isEmpty() || query.codePointCount(0, query.length()) > MAX_QUERY) {
            throw invalid("q");
        }
        int limit = rawLimit == null ? DEFAULT_LIMIT : rawLimit;
        if (limit < 1 || limit > MAX_LIMIT) throw invalid("limit");

        limiter.acquire(userId);
        List<com.minimydocs.rag.Match> matches;
        try {
            matches = retrieval.searchLibrary(userId, query, limit);
        } catch (AiUnavailableException e) {
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        var titles = new HashMap<Long, String>();
        documents.findTitles(userId, matches.stream().map(m -> m.documentId()).distinct().toList())
                .forEach(row -> titles.put((Long) row[0], (String) row[1]));
        var hits = matches.stream()
                .filter(m -> titles.containsKey(m.documentId())) // bị xóa trong lúc tìm
                .map(m -> new Hit(m.documentId(), titles.get(m.documentId()), m.pageNumber(), snippet(m.content(), query),
                        m.score()))
                .toList();
        return new Result(query, hits);
    }

    private static String snippet(String content, String query) {
        var text = content.strip();
        var best = Excerpts.best(text, query, SNIPPET);
        return (text.startsWith(best) ? "" : "…") + best + (text.endsWith(best) ? "" : "…");
    }

    private static ApiException invalid(String parameter) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("parameter", parameter));
    }
}
