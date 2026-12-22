package com.minimydocs.rag;

import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Truy xuất theo cosine tính trong Java (FR-RET-02, 03). Lọc theo chủ sở hữu trước khi tính điểm; chỉ so vector cùng
 * model (DR-07). Không có chunk nào thì không gọi Gemini.
 */
@Service
public class CosineRetrievalService implements RetrievalService {
    private static final int PER_DOCUMENT = 3;

    private final OwnershipService ownership;
    private final DocumentChunkRepository chunks;
    private final EmbeddingService embeddings;
    private final int topK;
    private final double minScore;
    private final int scanBatch;

    CosineRetrievalService(OwnershipService ownership, DocumentChunkRepository chunks, EmbeddingService embeddings,
            @Value("${app.rag.top-k:5}") int topK, @Value("${app.rag.min-score:0.55}") double minScore,
            @Value("${app.rag.scan-batch:1000}") int scanBatch) {
        this.ownership = ownership;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.topK = topK;
        this.minScore = minScore;
        this.scanBatch = scanBatch;
    }

    @Override
    public List<Match> retrieve(long userId, long documentId, String question) {
        return search(userId, List.of(documentId), question, topK, documentId);
    }

    @Override
    public List<Match> retrieve(long userId, List<Long> documentIds, String question) {
        return search(userId, documentIds, question, PER_DOCUMENT, null);
    }

    @Override
    public List<Match> retrieveLibrary(long userId, String question) {
        return searchLibrary(userId, question, topK);
    }

    @Override
    public List<Match> searchLibrary(long userId, String query, int limit) {
        var model = embeddings.model();
        var page = org.springframework.data.domain.PageRequest.ofSize(scanBatch);
        var batch = chunks.findVectorsAfter(userId, model, 0L, page);
        if (batch.isEmpty()) return List.of();

        var vector = AiUsage.in(userId, null, () -> embeddings.embedQuery(query));
        // Đọc theo lô và chỉ giữ (id, điểm) của đoạn đạt ngưỡng: bộ nhớ không phụ thuộc số chunk của người dùng
        var scored = new java.util.ArrayList<Scored>();
        while (!batch.isEmpty()) {
            for (var v : batch) {
                double score = cosine(vector, v.embedding());
                if (score >= minScore) scored.add(new Scored(v.chunkId(), v.documentId(), score));
            }
            if (batch.size() < scanBatch) break;
            batch = chunks.findVectorsAfter(userId, model, batch.getLast().chunkId(), page);
        }
        var taken = new HashMap<Long, Integer>();
        var best = scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparingLong(Scored::chunkId))
                .filter(e -> taken.merge(e.documentId(), 1, Integer::sum) <= PER_DOCUMENT)
                .limit(limit)
                .toList();
        if (best.isEmpty()) return List.of();

        var contents = new HashMap<Long, DocumentChunk>();
        chunks.findOwned(best.stream().map(Scored::chunkId).toList(), userId).forEach(c -> contents.put(c.getId(), c));
        return best.stream()
                .filter(e -> contents.containsKey(e.chunkId()))
                .map(e -> match(e.documentId(), contents.get(e.chunkId()), e.score()))
                .toList();
    }

    private record Scored(long chunkId, long documentId, double score) {}

    private List<Match> search(long userId, List<Long> documentIds, String question, int perDocument, Long usageFor) {
        documentIds.forEach(id -> ownership.document(id, userId)); // kiểm tra hết trước khi gọi Gemini
        var model = embeddings.model();
        var candidates = documentIds.stream()
                .flatMap(id -> chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(id, userId).stream()
                        .filter(c -> c.getEmbedding() != null && model.equals(c.getEmbeddingModel()))
                        .map(c -> Map.entry(id, c)))
                .toList();
        if (candidates.isEmpty()) return List.of();

        var query = AiUsage.in(userId, usageFor, () -> embeddings.embedQuery(question));
        var taken = new HashMap<Long, Integer>();
        return candidates.stream()
                .map(c -> match(c.getKey(), c.getValue(), cosine(query, c.getValue().getEmbedding())))
                .filter(m -> m.score() >= minScore)
                .sorted(Comparator.comparingDouble(Match::score).reversed())
                .filter(m -> taken.merge(m.documentId(), 1, Integer::sum) <= perDocument)
                .limit(topK)
                .toList();
    }

    private static Match match(long documentId, DocumentChunk chunk, double score) {
        return new Match(chunk.getId(), documentId, chunk.getPageNumber(), chunk.getContent(), score);
    }

    /** Vector rỗng hoặc khác số chiều thì coi như không liên quan. */
    static double cosine(float[] a, float[] b) {
        if (a.length != b.length) return 0;
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        return normA == 0 || normB == 0 ? 0 : dot / Math.sqrt(normA * normB);
    }
}
