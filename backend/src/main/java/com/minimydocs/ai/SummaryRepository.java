package com.minimydocs.ai;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SummaryRepository extends JpaRepository<Summary, Long> {
    Optional<Summary> findByDocumentIdAndDocumentUserId(Long documentId, Long userId);

    long countByDocumentUserIdAndCreatedAtAfter(Long userId, java.time.Instant after);

    /** Xóa thẳng bằng SQL để lệnh xóa chạy trước lệnh chèn bản mới. */
    @Modifying
    @Query("delete from Summary s where s.document.id = :documentId")
    void deleteByDocumentId(Long documentId);
}
