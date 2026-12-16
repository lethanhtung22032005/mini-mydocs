package com.minimydocs.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;

/** Không @Transactional: cần thấy đúng thứ tự xóa/chèn khi commit thật. */
@SpringBootTest
class ChunkStoreTest extends MySqlTest {

    @Autowired ChunkStore store;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired DocumentChunkRepository chunks;

    Long userId;
    Document document;

    @BeforeEach
    void duLieu() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("Người dùng");
        user.setPasswordHash("x");
        userId = users.save(user).getId();

        var d = new Document();
        d.setUser(user);
        d.setTitle("t");
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/t.pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256("a".repeat(64));
        document = documents.save(d);
    }

    private void luu(List<TextChunk> pieces) {
        store.replace(document, pieces, pieces.stream().map(p -> new float[] {p.chunkIndex(), 0.5f}).toList(), "m1");
    }

    private List<DocumentChunk> daLuu() {
        return chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(document.getId(), userId);
    }

    @Test
    void luuChunkGiuSoTrang() {
        luu(List.of(new TextChunk(1, 0, "một 😀", 2), new TextChunk(3, 1, "ba", 1)));

        assertThat(daLuu())
                .extracting(DocumentChunk::getPageNumber, DocumentChunk::getChunkIndex,
                        DocumentChunk::getContent, DocumentChunk::getTokenCount)
                .containsExactly(tuple(1, 0, "một 😀", 2), tuple(3, 1, "ba", 1));
        assertThat(daLuu()).allSatisfy(c -> {
            assertThat(c.getEmbedding()).containsExactly(c.getChunkIndex(), 0.5f);
            assertThat(c.getEmbeddingModel()).isEqualTo("m1");
        });
    }

    @Test
    void chiaLaiThiThayChunkCu() {
        luu(List.of(new TextChunk(1, 0, "cũ 1", 1), new TextChunk(2, 1, "cũ 2", 1)));
        luu(List.of(new TextChunk(1, 0, "mới", 1)));

        assertThat(daLuu()).extracting(DocumentChunk::getContent).containsExactly("mới");
    }
}
