package com.minimydocs.chat;

import com.minimydocs.common.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

    /** @param scopeName mô tả phạm vi nhiều tài liệu hoặc danh mục; null khi là một tài liệu */
    public record SessionInfo(long sessionId, ChatScope scope, Long documentId, String scopeName, String title,
            Instant updatedAt) {
        static SessionInfo of(ChatSession s) {
            var scopeName = switch (s.getScope()) {
                case DOCUMENT -> null;
                case MULTI -> s.getDocuments().size() + " tài liệu";
                case CATEGORY -> s.getCategory() == null ? "Danh mục đã xóa" : "Danh mục: " + s.getCategory().getName();
                case LIBRARY -> "Toàn bộ thư viện";
            };
            return new SessionInfo(s.getId(), s.getScope(),
                    s.getDocument() == null ? null : s.getDocument().getId(), scopeName, s.getTitle(),
                    s.getUpdatedAt());
        }
    }

    /** Đúng một trong ba: danh sách tài liệu, một danh mục, hoặc {@code library: true} (toàn bộ thư viện). */
    public record ScopeRequest(List<Long> documentIds, Long categoryId, Boolean library) {}

    /** Độ dài kiểm ở {@code ChatService.rename}: tính theo code point. */
    public record RenameRequest(@NotBlank String title) {
        public RenameRequest {
            title = Texts.clean(title);
        }
    }

    public record AskRequest(@NotBlank @Size(max = 1000) String question) {
        public AskRequest {
            question = Texts.clean(question);
        }
    }
}
