package com.minimydocs.rag;

import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Truy xuất theo cosine tính trong Java (FR-RET-02, 03). Lọc theo chủ sở hữu trước khi tính điểm; chỉ so vector cùng
 * model (DR-07). Không có chunk nào thì không gọi Gemini.
 */
@Service
public class CosineRetrievalService implements RetrievalService {
    private final OwnershipService ownership;
    private final DocumentChunkRepository chunks;
    private final EmbeddingService embeddings;
    private final int topK;
    private final double minScore;

    CosineRetrievalService(OwnershipService ownership, DocumentChunkRepository chunks, EmbeddingService embeddings,
            @Value("${app.rag.top-k:5}") int topK, @Value("${app.rag.min-score:0.55}") double minScore) {
        this.ownership = ownership;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.topK = topK;
        this.minScore = minScore;
    }

    @Override
    public List<Match> retrieve(long userId, long documentId, String question) {
        ownership.document(documentId, userId);
        var model = embeddings.model();
        var candidates = chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(documentId, userId).stream()
                .filter(c -> c.getEmbedding() != null && model.equals(c.getEmbeddingModel()))
                .toList();
        if (candidates.isEmpty()) return List.of();

        var query = AiUsage.in(userId, documentId, () -> embeddings.embedQuery(question));
        return candidates.stream()
                .map(c -> match(documentId, c, cosine(query, c.getEmbedding())))
                .filter(m -> m.score() >= minScore)
                .sorted(Comparator.comparingDouble(Match::score).reversed())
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
