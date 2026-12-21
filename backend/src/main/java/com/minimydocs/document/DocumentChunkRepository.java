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

    /** Vector của mọi chunk thuộc tài liệu READY của người dùng, chỉ cùng model (DR-07). */
    @Query("select new com.minimydocs.document.ChunkVector(c.id, c.document.id, c.pageNumber, c.embedding) "
            + "from DocumentChunk c where c.document.user.id = :userId "
            + "and c.document.status = com.minimydocs.document.DocumentStatus.READY "
            + "and c.embeddingModel = :model and c.embedding is not null")
    List<ChunkVector> findVectors(Long userId, String model);

    /** Nội dung các chunk đã chọn, vẫn lọc theo chủ sở hữu. */
    @Query("select c from DocumentChunk c where c.id in :ids and c.document.user.id = :userId")
    List<DocumentChunk> findOwned(List<Long> ids, Long userId);
}
