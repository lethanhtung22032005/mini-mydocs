package com.minimydocs.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.MySqlTest;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.processing.ChunkStore;
import com.minimydocs.processing.TextChunk;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Tìm toàn thư viện đọc vector theo lô, không nạp hết vào bộ nhớ (kết quả vẫn đúng khi vượt qua nhiều lô). */
@SpringBootTest(properties = "app.rag.scan-batch=2")
class SearchBatchTest extends MySqlTest {

    @Autowired RetrievalService retrieval;
    @Autowired ChunkStore store;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @MockitoSpyBean DocumentChunkRepository chunks;
    @MockitoBean EmbeddingService embeddings;

    @Test
    void docNhieuLoNhungKetQuaDungThuTuVaMoiTaiLieuToiDaBaDoan() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("A");
        user.setPasswordHash("x");
        user = users.save(user);
        when(embeddings.model()).thenReturn("m1");
        when(embeddings.embedQuery("q")).thenReturn(new float[] {1, 0});
        var first = document(user);
        var second = document(user);
        put(first, 0.99f, 0.98f, 0.97f, 0.96f, 0.2f);
        put(second, 0.95f, 0.94f);

        var matches = retrieval.searchLibrary(user.getId(), "q", 10);

        assertThat(matches).extracting(Match::score).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(matches).hasSize(5);
        assertThat(matches.stream().filter(m -> m.documentId().equals(first.getId()))).hasSize(3);
        verify(chunks, atLeast(4)).findVectorsAfter(any(), any(), any(), any());
    }

    private Document document(User owner) {
        var d = new Document();
        d.setUser(owner);
        d.setTitle("t");
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/" + UUID.randomUUID() + ".pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256(UUID.randomUUID().toString().replace("-", "").repeat(2));
        d.setStatus(DocumentStatus.READY);
        return documents.save(d);
    }

    private void put(Document d, float... scores) {
        var pieces = new ArrayList<TextChunk>();
        var vectors = new ArrayList<float[]>();
        for (int i = 0; i < scores.length; i++) {
            pieces.add(new TextChunk(i + 1, i, "đoạn " + scores[i], 2));
            vectors.add(new float[] {3 * scores[i], 3 * (float) Math.sqrt(1 - scores[i] * scores[i])});
        }
        store.replace(d, pieces, vectors, "m1");
    }
}
