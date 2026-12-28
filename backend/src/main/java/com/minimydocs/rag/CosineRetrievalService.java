package com.minimydocs.rag;

import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentChunkRepository.KeywordScore;
import com.minimydocs.document.VectorStamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Truy xuất theo cosine tính trong Java (FR-RET-02, 03). Lọc theo chủ sở hữu trước khi tính điểm; chỉ so vector cùng
 * model (DR-07). Không có chunk nào thì không gọi Gemini. Vector lấy qua {@link VectorCache}; nội dung chỉ đọc cho
 * các đoạn được chọn.
 *
 * <p>Tìm kiếm kết hợp (FR-RET-08): cosine quyết định đoạn nào đủ liên quan, từ khóa chỉ xếp lại các đoạn đó. Đoạn khớp
 * từ khóa nhất được cộng {@code keyword-weight}, đoạn khác theo tỉ lệ. Lý do chọn trọng số nhỏ: docs/06-danh-gia-rag.md.
 */
@Service
public class CosineRetrievalService implements RetrievalService {
    private static final int PER_DOCUMENT = 3;

    private final OwnershipService ownership;
    private final DocumentChunkRepository chunks;
    private final EmbeddingService embeddings;
    private final VectorCache vectors;
    private final int topK;
    private final double minScore;
    private final double keywordWeight;

    CosineRetrievalService(OwnershipService ownership, DocumentChunkRepository chunks, EmbeddingService embeddings,
            VectorCache vectors, @Value("${app.rag.top-k:5}") int topK,
            @Value("${app.rag.min-score:0.55}") double minScore,
            @Value("${app.rag.keyword-weight:0.05}") double keywordWeight) {
        this.ownership = ownership;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.vectors = vectors;
        this.topK = topK;
        this.minScore = minScore;
        this.keywordWeight = keywordWeight;
    }

    @Override
    public List<Match> retrieve(long userId, long documentId, String question) {
        return searchIn(userId, List.of(documentId), question, topK, documentId);
    }

    @Override
    public List<Match> retrieve(long userId, List<Long> documentIds, String question) {
        return searchIn(userId, documentIds, question, PER_DOCUMENT, null);
    }

    @Override
    public List<Match> retrieveLibrary(long userId, String question) {
        return searchLibrary(userId, question, topK);
    }

    @Override
    public List<Match> searchLibrary(long userId, String query, int limit) {
        return search(userId, () -> chunks.findLibraryStamps(userId), query, PER_DOCUMENT, limit, null);
    }

    private List<Match> searchIn(long userId, List<Long> documentIds, String question, int perDocument, Long usageFor) {
        documentIds.forEach(id -> ownership.document(id, userId)); // kiểm tra hết trước khi gọi Gemini
        return search(userId, () -> chunks.findStamps(documentIds, userId), question, perDocument, topK, usageFor);
    }

    private record Scored(long chunkId, long documentId, double score) {}

    private List<Match> search(long userId, Supplier<List<VectorStamp>> stamps, String question, int perDocument,
            int limit, Long usageFor) {
        var query = new float[1][];
        var found = searchOnce(userId, stamps.get(), question, perDocument, limit, usageFor, query);
        // Có đoạn biến mất giữa chừng: tài liệu vừa xử lý lại xong. Tính lại một lần trên bản mới, không gọi lại Gemini
        if (!found.complete()) {
            found = searchOnce(userId, stamps.get(), question, perDocument, limit, usageFor, query);
        }
        return found.matches();
    }

    private record Found(List<Match> matches, boolean complete) {}

    /** @param query vector câu hỏi, tính khi cần rồi giữ lại cho lần sau */
    private Found searchOnce(long userId, List<VectorStamp> stamps, String question, int perDocument, int limit,
            Long usageFor, float[][] query) {
        // Chỉ giữ (id, điểm) của đoạn đạt ngưỡng: bộ nhớ không phụ thuộc số chunk của người dùng
        var scored = new ArrayList<Scored>();
        vectors.forEach(userId, stamps, embeddings.model(), document -> {
            if (document.chunkIds().length == 0) return;
            // tới đây mới chắc có đoạn để so, lúc đó mới gọi Gemini (một lần)
            if (query[0] == null) {
                query[0] = VectorCache.unit(AiUsage.in(userId, usageFor, () -> embeddings.embedQuery(question)));
            }
            for (int i = 0; i < document.chunkIds().length; i++) {
                double score = dot(query[0], document.units()[i]);
                if (score >= minScore) scored.add(new Scored(document.chunkIds()[i], document.documentId(), score));
            }
        });
        var bonus = keywordBonus(userId, scored, question);
        var taken = new HashMap<Long, Integer>();
        var best = scored.stream()
                .sorted(Comparator.comparingDouble((Scored e) -> e.score() + bonus.getOrDefault(e.chunkId(), 0.0))
                        .reversed().thenComparingLong(Scored::chunkId))
                .filter(e -> taken.merge(e.documentId(), 1, Integer::sum) <= perDocument)
                .limit(limit)
                .toList();
        if (best.isEmpty()) return new Found(List.of(), true);

        var contents = new HashMap<Long, DocumentChunk>();
        chunks.findOwned(best.stream().map(Scored::chunkId).toList(), userId).forEach(c -> contents.put(c.getId(), c));
        var matches = best.stream()
                .filter(e -> contents.containsKey(e.chunkId()))
                .map(e -> match(e.documentId(), contents.get(e.chunkId()), e.score()))
                .toList();
        return new Found(matches, matches.size() == best.size());
    }

    private Map<Long, Double> keywordBonus(long userId, List<Scored> scored, String question) {
        var query = Keywords.of(question);
        if (keywordWeight <= 0 || scored.size() < 2 || query.isEmpty()) return Map.of();
        // Chỉ so giữa các đoạn đạt ngưỡng: đoạn bị loại mà lặp từ khóa nhiều lần sẽ kéo điểm của đoạn khác về gần 0
        var candidates = scored.stream().map(Scored::chunkId).collect(Collectors.toSet());
        var documentIds = scored.stream().map(Scored::documentId).distinct().toList();
        var found = chunks.findKeywordScores(query, documentIds, userId).stream()
                .filter(k -> candidates.contains(k.getChunkId())).toList();
        double max = found.stream().mapToDouble(KeywordScore::getScore).max().orElse(0);
        if (max <= 0) return Map.of();
        return found.stream().collect(Collectors.toMap(KeywordScore::getChunkId, k -> keywordWeight * k.getScore() / max));
    }

    private static Match match(long documentId, DocumentChunk chunk, double score) {
        return new Match(chunk.getId(), documentId, chunk.getPageNumber(), chunk.getContent(), score);
    }

    /** Hai vector đã có độ dài 1. Khác số chiều thì coi như không liên quan. */
    private static double dot(float[] a, float[] b) {
        if (a.length != b.length) return 0;
        double dot = 0;
        for (int i = 0; i < a.length; i++) dot += (double) a[i] * b[i];
        return dot;
    }
}
