package com.minimydocs.chat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    /** Phiên dùng gần nhất của tài liệu. */
    Optional<ChatSession> findFirstByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(Long documentId, Long userId);

    List<ChatSession> findByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(Long documentId, Long userId);

    List<ChatSession> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId);

    /** Đánh dấu phiên vừa có tin nhắn mới. */
    @Modifying
    @Query("update ChatSession s set s.updatedAt = :now where s.id = :id")
    void touch(long id, Instant now);

    Optional<ChatSession> findByIdAndUserId(Long id, Long userId);
}
