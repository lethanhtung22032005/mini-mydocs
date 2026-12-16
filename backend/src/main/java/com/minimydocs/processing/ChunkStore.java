package com.minimydocs.processing;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChunkStore {
    private final DocumentChunkRepository chunks;

    /** Thay toàn bộ chunk của tài liệu trong một transaction. */
    @Transactional
    public void replace(Document document, List<TextChunk> pieces) {
        chunks.deleteByDocumentId(document.getId());
        chunks.saveAll(pieces.stream().map(p -> {
            var chunk = new DocumentChunk();
            chunk.setDocument(document);
            chunk.setPageNumber(p.pageNumber());
            chunk.setChunkIndex(p.chunkIndex());
            chunk.setContent(p.content());
            chunk.setTokenCount(p.tokenCount());
            return chunk;
        }).toList());
    }
}
