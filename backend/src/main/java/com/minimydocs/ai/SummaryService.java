package com.minimydocs.ai;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.processing.PageText;
import com.minimydocs.processing.PageTexts;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Lưu và trả bản tóm tắt (FR-SUM-05). Chỉ gọi Gemini khi người dùng bấm tạo hoặc tạo lại. */
@Service
public class SummaryService {

    public record SummaryResponse(String language, String overview, List<KeyPoint> keyPoints, List<String> keywords,
            Instant createdAt) {
        static SummaryResponse of(Summary s) {
            return new SummaryResponse(s.getLanguage(), s.getOverview(), s.getKeyPoints(), s.getKeywords(),
                    s.getCreatedAt());
        }
    }

    private final OwnershipService ownership;
    private final UserRepository users;
    private final DocumentChunkRepository chunks;
    private final SummaryRepository summaries;
    private final SummaryGenerator generator;
    private final TransactionTemplate transaction;

    SummaryService(OwnershipService ownership, UserRepository users, DocumentChunkRepository chunks,
            SummaryRepository summaries, SummaryGenerator generator, PlatformTransactionManager transactionManager) {
        this.ownership = ownership;
        this.users = users;
        this.chunks = chunks;
        this.summaries = summaries;
        this.generator = generator;
        this.transaction = new TransactionTemplate(transactionManager);
        // không khóa khoảng trống chỉ mục summaries khi nhiều người lưu cùng lúc
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public SummaryResponse show(long userId, long documentId) {
        return ownership.summary(documentId, userId).map(SummaryResponse::of)
                .orElseThrow(() -> new ApiException(ErrorCode.SUMMARY_NOT_FOUND));
    }

    /** Gọi Gemini ngoài giao dịch; lỗi thì bản cũ (nếu có) giữ nguyên. */
    public SummaryResponse create(long userId, long documentId) {
        var document = ownership.document(documentId, userId);
        if (document.getStatus() != DocumentStatus.READY) {
            throw new ApiException(ErrorCode.DOCUMENT_NOT_READY);
        }
        var language = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)).getAiLanguage();
        var stored = chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(documentId, userId).stream()
                .map(c -> new PageText(c.getPageNumber(), c.getContent()))
                .toList();
        var sections = PageTexts.merge(stored).stream()
                .map(p -> new SummaryGenerator.Section(p.pageNumber(), p.text()))
                .toList();
        SummaryGenerator.SummaryResult result;
        try {
            result = AiUsage.in(userId, documentId, () -> generator.generate(sections, language));
        } catch (AiUnavailableException e) {
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        return transaction.execute(status -> {
            users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            var current = ownership.document(documentId, userId); // có thể đã bị xóa trong lúc chờ Gemini
            summaries.deleteByDocumentId(documentId);
            var summary = new Summary();
            summary.setDocument(current);
            summary.setLanguage(language);
            summary.setOverview(result.overview());
            summary.setKeyPoints(result.keyPoints());
            summary.setKeywords(result.keywords());
            summary.setModel(generator.model());
            summary.setPromptVersion(SummaryGenerator.PROMPT_VERSION);
            return SummaryResponse.of(summaries.saveAndFlush(summary));
        });
    }
}
