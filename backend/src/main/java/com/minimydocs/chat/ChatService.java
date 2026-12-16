package com.minimydocs.chat;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentStatus;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final OwnershipService ownership;
    private final UserRepository users;
    private final ChatSessionRepository sessions;
    private final MessageCitationRepository citations;

    /** Phiên mặc định của tài liệu (tạo nếu chưa có) kèm lịch sử. */
    @Transactional
    public ChatDtos.ChatResponse open(long userId, long documentId) {
        // khóa người dùng: hai tab mở cùng lúc không tạo hai phiên
        var user = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var document = requireReady(userId, documentId);
        var session = sessions.findByDocumentIdAndUserId(documentId, userId).orElseGet(() -> {
            var created = new ChatSession();
            created.setUser(user);
            created.setDocument(document);
            return sessions.save(created);
        });
        return new ChatDtos.ChatResponse(session.getId(), history(session.getId(), userId));
    }

    private Document requireReady(long userId, long documentId) {
        var document = ownership.document(documentId, userId);
        if (document.getStatus() != DocumentStatus.READY) {
            throw new ApiException(ErrorCode.DOCUMENT_NOT_READY);
        }
        return document;
    }

    private List<ChatDtos.Message> history(long sessionId, long userId) {
        var messages = ownership.messages(sessionId, userId);
        var sources = citations
                .findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(
                        messages.stream().map(ChatMessage::getId).toList(), userId)
                .stream()
                .collect(Collectors.groupingBy(c -> c.getMessage().getId(),
                        Collectors.mapping(ChatDtos.Citation::of, Collectors.toList())));
        return messages.stream()
                .map(m -> ChatDtos.Message.of(m, sources.getOrDefault(m.getId(), List.of())))
                .toList();
    }
}
