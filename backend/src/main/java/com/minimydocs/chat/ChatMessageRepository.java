package com.minimydocs.chat;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findBySessionIdAndSessionUserIdOrderByCreatedAtAscIdAsc(Long sessionId, Long userId);

    long countBySessionUserIdAndRoleAndCreatedAtAfter(Long userId, MessageRole role, java.time.Instant after);
}
