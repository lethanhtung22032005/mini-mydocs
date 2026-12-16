package com.minimydocs.chat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    /** Phiên dùng gần nhất của tài liệu. */
    Optional<ChatSession> findFirstByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(Long documentId, Long userId);

    List<ChatSession> findByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(Long documentId, Long userId);

    List<ChatSession> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId);

    /** Phiên chưa hỏi gì và chưa đặt tên, để "chat mới" dùng lại. */
    @Query("""
            select s from ChatSession s where s.document.id = :documentId and s.user.id = :userId and s.title is null
            and not exists (select m.id from ChatMessage m where m.session = s)
            order by s.updatedAt desc, s.id desc""")
    List<ChatSession> findUnused(long documentId, long userId, Limit limit);

    /** Đổi tên mà không đổi updated_at: thứ tự phiên là theo lần dùng, không theo lần đổi tên. */
    @Modifying(clearAutomatically = true)
    @Query("update ChatSession s set s.title = :title where s.id = :id")
    void rename(long id, String title);

    /** Đánh dấu phiên vừa có tin nhắn mới. */
    @Modifying
    @Query("update ChatSession s set s.updatedAt = :now where s.id = :id")
    void touch(long id, Instant now);

    Optional<ChatSession> findByIdAndUserId(Long id, Long userId);
}
