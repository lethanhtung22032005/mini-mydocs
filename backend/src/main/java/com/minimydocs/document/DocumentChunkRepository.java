package com.minimydocs.document;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, Long> {
    List<DocumentChunk> findByDocumentIdAndDocumentUserIdOrderByChunkIndex(Long documentId, Long userId);

    void deleteByDocumentId(Long documentId);
}
