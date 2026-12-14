package com.minimydocs.chat;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    Optional<ChatSession> findByDocumentIdAndUserId(Long documentId, Long userId);

    Optional<ChatSession> findByIdAndUserId(Long id, Long userId);
}
