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
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Lưu và trả bản tóm tắt (FR-SUM-05). Chỉ gọi Gemini khi người dùng bấm tạo hoặc tạo lại. */
@Service
public class SummaryService {

    /** {@code pageFrom} = {@code pageTo} = 0 là cả tài liệu. */
    public record SummaryResponse(String language, String overview, List<KeyPoint> keyPoints, List<String> keywords,
            Instant createdAt, SummaryStyle style, int pageFrom, int pageTo) {
        static SummaryResponse of(Summary s) {
            return new SummaryResponse(s.getLanguage(), s.getOverview(), s.getKeyPoints(), s.getKeywords(),
                    s.getCreatedAt(), s.getStyle(), s.getPageFrom(), s.getPageTo());
        }
    }

    /** Một bản đã lưu, không kèm nội dung. */
    public record Variant(SummaryStyle style, int pageFrom, int pageTo, Instant createdAt) {}

    /** Kiểu và khoảng trang được yêu cầu; thiếu cả hai đầu khoảng là cả tài liệu. */
    public record Options(SummaryStyle style, Integer pageFrom, Integer pageTo) {
        public Options {
            if (style == null) style = SummaryStyle.KEY_POINTS;
        }

        int from() {
            return pageFrom == null ? 0 : pageFrom;
        }

        int to() {
            return pageTo == null ? 0 : pageTo;
        }
    }

    private final OwnershipService ownership;
    private final UserRepository users;
    private final DocumentChunkRepository chunks;
    private final SummaryRepository summaries;
    private final SummaryGenerator generator;
    private final AiQuota quota;
    private final TransactionTemplate transaction;

    SummaryService(OwnershipService ownership, UserRepository users, DocumentChunkRepository chunks,
            SummaryRepository summaries, SummaryGenerator generator, AiQuota quota,
            PlatformTransactionManager transactionManager) {
        this.ownership = ownership;
        this.users = users;
        this.chunks = chunks;
        this.summaries = summaries;
        this.generator = generator;
        this.quota = quota;
        this.transaction = new TransactionTemplate(transactionManager);
        // không khóa khoảng trống chỉ mục summaries khi nhiều người lưu cùng lúc
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public SummaryResponse show(long userId, long documentId, Options options) {
        return ownership.summary(documentId, userId, options.style(), options.from(), options.to())
                .map(SummaryResponse::of)
                .orElseThrow(() -> new ApiException(ErrorCode.SUMMARY_NOT_FOUND));
    }

    public List<Variant> list(long userId, long documentId) {
        ownership.document(documentId, userId);
        return summaries.findByDocumentIdAndDocumentUserIdOrderByCreatedAtDescIdDesc(documentId, userId).stream()
                .map(s -> new Variant(s.getStyle(), s.getPageFrom(), s.getPageTo(), s.getCreatedAt()))
                .toList();
    }

    /** Kết quả Gemini vừa trả, chưa lưu. */
    public record Generated(SummaryGenerator.SummaryResult result, String language) {}

    /**
     * Kiểm tra quyền, trạng thái, hạn mức rồi gọi Gemini, không lưu gì. Gọi ngoài giao dịch.
     *
     * @param avoid các câu hỏi đã có, chỉ dùng cho kiểu câu hỏi ôn tập
     */
    public Generated generate(long userId, long documentId, Options options, List<String> avoid) {
        var document = ownership.document(documentId, userId);
        if (document.getStatus() != DocumentStatus.READY) {
            throw new ApiException(ErrorCode.DOCUMENT_NOT_READY);
        }
        checkRange(options, document.getPageCount());
        var language = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)).getAiLanguage();
        var stored = chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(documentId, userId).stream()
                .map(c -> new PageText(c.getPageNumber(), c.getContent()))
                .toList();
        var sections = PageTexts.merge(stored).stream()
                .filter(p -> options.from() == 0
                        || (p.pageNumber() >= options.from() && p.pageNumber() <= options.to()))
                .map(p -> new SummaryGenerator.Section(p.pageNumber(), p.text()))
                .toList();
        if (options.from() != 0 && sections.isEmpty()) {
            throw invalidRange("Các trang này không có chữ để tóm tắt");
        }
        var ticket = quota.reserve(userId, AiOperation.SUMMARY);
        SummaryGenerator.SummaryResult result;
        try {
            result = AiUsage.in(userId, documentId, () -> generator.generate(sections, language, options.style(), avoid));
        } catch (AiUnavailableException e) {
            quota.refund(ticket);
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        return new Generated(result, language);
    }

    /** Lỗi thì bản cũ (nếu có) giữ nguyên. */
    public SummaryResponse create(long userId, long documentId, Options options) {
        var generated = generate(userId, documentId, options, List.of());
        var result = generated.result();
        return transaction.execute(status -> {
            users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            var current = ownership.document(documentId, userId); // có thể đã bị xóa trong lúc chờ Gemini
            summaries.deleteVariant(documentId, options.style(), options.from(), options.to());
            var summary = new Summary();
            summary.setDocument(current);
            summary.setStyle(options.style());
            summary.setPageFrom(options.from());
            summary.setPageTo(options.to());
            summary.setLanguage(generated.language());
            summary.setOverview(result.overview());
            summary.setKeyPoints(result.keyPoints());
            summary.setKeywords(result.keywords());
            summary.setModel(generator.model());
            summary.setPromptVersion(SummaryGenerator.PROMPT_VERSION);
            return SummaryResponse.of(summaries.saveAndFlush(summary));
        });
    }

    private static void checkRange(Options options, Integer pageCount) {
        if (options.pageFrom() == null && options.pageTo() == null) return;
        int last = pageCount == null ? 0 : pageCount;
        if (options.pageFrom() == null || options.pageTo() == null || options.from() < 1
                || options.from() > options.to() || options.to() > last) {
            throw invalidRange("Khoảng trang phải nằm trong 1–" + last);
        }
    }

    private static ApiException invalidRange(String message) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("pageFrom", message));
    }
}
