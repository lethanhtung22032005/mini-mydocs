package com.minimydocs.processing;

import java.util.List;
import java.util.stream.IntStream;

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
    public void replace(Document document, List<TextChunk> pieces, List<float[]> vectors, String embeddingModel) {
        chunks.deleteByDocumentId(document.getId());
        chunks.saveAll(IntStream.range(0, pieces.size()).mapToObj(i -> {
            var p = pieces.get(i);
            var chunk = new DocumentChunk();
            chunk.setDocument(document);
            chunk.setPageNumber(p.pageNumber());
            chunk.setChunkIndex(p.chunkIndex());
            chunk.setContent(p.content());
            chunk.setTokenCount(p.tokenCount());
            chunk.setEmbedding(vectors.get(i));
            chunk.setEmbeddingModel(embeddingModel);
            return chunk;
        }).toList());
    }
}
