package com.minimydocs.dashboard;

import com.minimydocs.ai.SummaryRepository;
import com.minimydocs.category.CategoryService;
import com.minimydocs.chat.ChatMessageRepository;
import com.minimydocs.chat.MessageRole;
import com.minimydocs.document.DocumentDtos.DocumentResponse;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentService;
import com.minimydocs.document.DocumentStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Số liệu trang tổng quan (FR-DSH-01..05). Số tóm tắt và câu hỏi đếm từ chính bảng dữ liệu: ai_usage_logs ghi
 * từng lần gọi Gemini nên tài liệu dài bị tính nhiều lần, câu "không tìm thấy" thì không có dòng nào.
 */
@Service
public class DashboardService {

    private static final String UNCATEGORIZED = "Chưa phân loại";
    private static final String UNCATEGORIZED_COLOR = "#94A3B8";

    public record CategoryCount(Long categoryId, String name, String color, long count) {}

    public record Dashboard(long totalDocuments, long readyDocuments, long failedDocuments, long usedBytes,
            long quotaBytes, List<CategoryCount> byCategory, List<DocumentResponse> recentDocuments,
            long summaries30d, long questions30d) {}

    private final DocumentRepository documents;
    private final DocumentService documentService;
    private final CategoryService categories;
    private final SummaryRepository summaries;
    private final ChatMessageRepository messages;
    private final long quotaBytes;

    DashboardService(DocumentRepository documents, DocumentService documentService, CategoryService categories,
            SummaryRepository summaries, ChatMessageRepository messages,
            @Value("${app.storage.quota-bytes}") long quotaBytes) {
        this.documents = documents;
        this.documentService = documentService;
        this.categories = categories;
        this.summaries = summaries;
        this.messages = messages;
        this.quotaBytes = quotaBytes;
    }

    /** Một giao dịch chỉ đọc nên các số khớp nhau tại cùng thời điểm. */
    @Transactional(readOnly = true)
    public Dashboard show(long userId) {
        var listed = categories.list(userId);
        var groups = new ArrayList<CategoryCount>();
        listed.items().forEach(c -> groups.add(new CategoryCount(c.id(), c.name(), c.color(), c.documentCount())));
        if (listed.uncategorizedCount() > 0) {
            groups.add(new CategoryCount(null, UNCATEGORIZED, UNCATEGORIZED_COLOR, listed.uncategorizedCount()));
        }
        var since = Instant.now().minus(Duration.ofDays(30));
        return new Dashboard(
                documents.countByUserId(userId),
                documents.countByUserIdAndStatus(userId, DocumentStatus.READY),
                documents.countByUserIdAndStatus(userId, DocumentStatus.FAILED),
                documents.tongDungLuong(userId),
                quotaBytes,
                groups,
                documentService.recent(userId),
                summaries.countByDocumentUserIdAndCreatedAtAfter(userId, since),
                messages.countBySessionUserIdAndRoleAndCreatedAtAfter(userId, MessageRole.USER, since));
    }
}
