package com.minimydocs.ai;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SummaryRepository extends JpaRepository<Summary, Long> {
    Optional<Summary> findByDocumentIdAndDocumentUserIdAndStyleAndPageFromAndPageTo(Long documentId, Long userId,
            SummaryStyle style, int pageFrom, int pageTo);

    java.util.List<Summary> findByDocumentIdAndDocumentUserIdOrderByCreatedAtDescIdDesc(Long documentId, Long userId);

    long countByDocumentUserIdAndCreatedAtAfter(Long userId, java.time.Instant after);

    /** Xóa thẳng bằng SQL để lệnh xóa chạy trước lệnh chèn bản mới. */
    @Modifying
    @Query("delete from Summary s where s.document.id = :documentId and s.style = :style "
            + "and s.pageFrom = :pageFrom and s.pageTo = :pageTo")
    void deleteVariant(Long documentId, SummaryStyle style, int pageFrom, int pageTo);
}
