package com.minimydocs.common;

import com.minimydocs.ai.Summary;
import com.minimydocs.ai.SummaryRepository;
import com.minimydocs.ai.SummaryStyle;
import com.minimydocs.category.Category;
import com.minimydocs.category.CategoryRepository;
import com.minimydocs.chat.ChatMessage;
import com.minimydocs.chat.ChatMessageRepository;
import com.minimydocs.chat.ChatSession;
import com.minimydocs.chat.ChatSessionRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cửa duy nhất để service lấy tài nguyên của người dùng (FR-AUTH-06, NFR-SEC-03).
 * Tài nguyên của người khác và tài nguyên không tồn tại đều ném cùng một lỗi NOT_FOUND,
 * để không lộ id nào có thật. Service nghiệp vụ không gọi repository theo id trần.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnershipService {

    private final DocumentRepository documents;
    private final CategoryRepository categories;
    private final ChatSessionRepository sessions;
    private final ChatMessageRepository messages;
    private final DocumentChunkRepository chunks;
    private final SummaryRepository summaries;

    public Document document(long id, long userId) {
        return found(documents.findByIdAndUserId(id, userId));
    }

    public Category category(long id, long userId) {
        return found(categories.findByIdAndUserId(id, userId));
    }

    public ChatSession chatSession(long id, long userId) {
        return found(sessions.findByIdAndUserId(id, userId));
    }

    public List<ChatMessage> messages(long sessionId, long userId) {
        chatSession(sessionId, userId);
        return messages.findBySessionIdAndSessionUserIdOrderByCreatedAtAscIdAsc(sessionId, userId);
    }

    public List<DocumentChunk> chunks(long documentId, long userId) {
        document(documentId, userId);
        return chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(documentId, userId);
    }

    /** NOT_FOUND nếu tài liệu không phải của người dùng; rỗng nếu tài liệu của họ chưa có tóm tắt. */
    public Optional<Summary> summary(long documentId, long userId) {
        return summary(documentId, userId, SummaryStyle.KEY_POINTS, 0, 0);
    }

    public Optional<Summary> summary(long documentId, long userId, SummaryStyle style, int pageFrom, int pageTo) {
        document(documentId, userId);
        return summaries.findByDocumentIdAndDocumentUserIdAndStyleAndPageFromAndPageTo(documentId, userId, style,
                pageFrom, pageTo);
    }

    private static <T> T found(Optional<T> resource) {
        return resource.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }
}
