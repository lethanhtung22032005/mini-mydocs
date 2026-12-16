package com.minimydocs.chat;

import java.time.Instant;
import java.util.List;

public final class ChatDtos {
    private ChatDtos() {}

    public record Citation(int sourceNo, long documentId, String documentTitle, int page, String excerpt,
            double score) {
        static Citation of(MessageCitation c) {
            return new Citation(c.getSourceNo(), c.getDocument().getId(), c.getDocument().getTitle(),
                    c.getPageNumber(), c.getExcerpt(), c.getScore());
        }
    }

    /** `answer` là nội dung tin nhắn, kể cả câu hỏi của người dùng (theo openapi.yaml). */
    public record Message(long messageId, MessageRole role, String answer, boolean notFound, List<Citation> citations,
            Instant createdAt) {
        static Message of(ChatMessage m, List<Citation> citations) {
            return new Message(m.getId(), m.getRole(), m.getContent(), m.isNotFound(), citations, m.getCreatedAt());
        }
    }

    public record ChatResponse(long sessionId, List<Message> messages) {}
}
