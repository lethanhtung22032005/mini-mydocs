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

    /** Dấu phiên bản vector của các tài liệu đã chọn; chỉ đọc chỉ mục (document_id, chunk_index), không đọc BLOB. */
    @Query("select new com.minimydocs.document.VectorStamp(c.document.id, max(c.id), count(c.id)) "
            + "from DocumentChunk c where c.document.id in :documentIds and c.document.user.id = :userId "
            + "group by c.document.id order by c.document.id")
    List<VectorStamp> findStamps(List<Long> documentIds, Long userId);

    /** Như {@link #findStamps}, trên mọi tài liệu READY của người dùng. */
    @Query("select new com.minimydocs.document.VectorStamp(c.document.id, max(c.id), count(c.id)) "
            + "from DocumentChunk c where c.document.user.id = :userId "
            + "and c.document.status = com.minimydocs.document.DocumentStatus.READY "
            + "group by c.document.id order by c.document.id")
    List<VectorStamp> findLibraryStamps(Long userId);

    /** Vector của các tài liệu, chỉ cùng model (DR-07). */
    @Query("select new com.minimydocs.document.ChunkVector(c.id, c.document.id, c.embedding) "
            + "from DocumentChunk c where c.document.id in :documentIds and c.document.user.id = :userId "
            + "and c.embeddingModel = :model and c.embedding is not null")
    List<ChunkVector> findVectors(List<Long> documentIds, Long userId, String model);

    /**
     * Điểm khớp từ khóa (FULLTEXT ngram) của các đoạn. Không dùng BOOLEAN MODE: ở đó mỗi từ là một cụm phải dò vị trí,
     * chậm gấp ba (T079).
     */
    @Query(value = "select c.id as chunkId, match(c.content) against(:query) as score "
            + "from document_chunks c join documents d on d.id = c.document_id "
            + "where match(c.content) against(:query) and d.id in (:documentIds) "
            + "and d.user_id = :userId", nativeQuery = true)
    List<KeywordScore> findKeywordScores(String query, List<Long> documentIds, Long userId);

    interface KeywordScore {
        long getChunkId();

        double getScore();
    }

    /** Nội dung các chunk đã chọn, vẫn lọc theo chủ sở hữu. */
    @Query("select c from DocumentChunk c where c.id in :ids and c.document.user.id = :userId")
    List<DocumentChunk> findOwned(List<Long> ids, Long userId);
}
