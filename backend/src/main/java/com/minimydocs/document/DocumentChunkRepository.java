package com.minimydocs.document;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, Long> {
    List<DocumentChunk> findByDocumentIdAndDocumentUserIdOrderByChunkIndex(Long documentId, Long userId);

    /** Xóa thẳng bằng SQL: xóa qua entity bị Hibernate xếp sau lệnh chèn, gây trùng (document_id, chunk_index). */
    @Modifying
    @Query("delete from DocumentChunk c where c.document.id = :documentId")
    void deleteByDocumentId(Long documentId);
}
