package com.minimydocs.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.processing.ChunkStore;
import com.minimydocs.processing.TextChunk;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class RetrievalServiceTest extends MySqlTest {

    @Autowired RetrievalService retrieval;
    @Autowired ChunkStore store;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @MockitoBean EmbeddingService embeddings;

    long userId;
    Document document;

    @BeforeEach
    void duLieu() {
        userId = user().getId();
        document = document(userId);
        when(embeddings.model()).thenReturn("m1");
        when(embeddings.embedQuery("hỏi")).thenReturn(new float[] {1, 0});
    }

    private User user() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("A");
        user.setPasswordHash("x");
        return users.save(user);
    }

    private Document document(long owner) {
        var d = new Document();
        d.setUser(users.getReferenceById(owner));
        d.setTitle("t");
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/t.pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256("a".repeat(64));
        return documents.save(d);
    }

    /** Chunk thứ i nằm ở trang i+1, vector có cosine với câu hỏi đúng bằng score thứ i (độ dài khác 1). */
    private void chunks(String model, float... scores) {
        var pieces = new ArrayList<TextChunk>();
        var vectors = new ArrayList<float[]>();
        for (int i = 0; i < scores.length; i++) {
            pieces.add(new TextChunk(i + 1, i, "đoạn " + scores[i], 2));
            float s = scores[i];
            vectors.add(new float[] {3 * s, 3 * (float) Math.sqrt(1 - s * s)});
        }
        store.replace(document, pieces, vectors, model);
    }

    @Test
    void traChunkTheoDiemGiamDanBoDuoiNguong() {
        chunks("m1", 0.6f, 0.9f, 0.5f, 0.7f);
        var scope = new AiUsage.Scope[1];
        when(embeddings.embedQuery("hỏi")).thenAnswer(call -> {
            scope[0] = AiUsage.current();
            return new float[] {1, 0};
        });

        var matches = retrieval.retrieve(userId, document.getId(), "hỏi");

        assertThat(matches).extracting(Match::pageNumber).containsExactly(2, 4, 1);
        assertThat(matches.get(0).score()).isCloseTo(0.9, within(1e-4));
        assertThat(matches.get(0).content()).isEqualTo("đoạn 0.9");
        assertThat(matches.get(0).chunkId()).isNotNull();
        assertThat(scope[0]).isEqualTo(new AiUsage.Scope(userId, document.getId()));
    }

    @Test
    void chiLayNamChunkTotNhat() {
        chunks("m1", 0.60f, 0.95f, 0.70f, 0.90f, 0.80f, 0.85f, 0.65f);

        assertThat(retrieval.retrieve(userId, document.getId(), "hỏi"))
                .extracting(Match::pageNumber).containsExactly(2, 4, 6, 5, 3);
    }

    @Test
    void khongDatNguongTraRong() {
        chunks("m1", 0.2f, 0.54f);

        assertThat(retrieval.retrieve(userId, document.getId(), "hỏi")).isEmpty();
    }

    @Test
    void taiLieuCuaNguoiKhacBao404VaKhongGoiGemini() {
        chunks("m1", 0.9f);
        long other = user().getId();

        assertThatThrownBy(() -> retrieval.retrieve(other, document.getId(), "hỏi")).isInstanceOf(ApiException.class);
        verify(embeddings, never()).embedQuery(any());
    }

    @Test
    void chunkCuaModelKhacBiBoVaKhongGoiGeminiKhiKhongCoChunk() {
        chunks("model-cu", 0.9f);

        assertThat(retrieval.retrieve(userId, document.getId(), "hỏi")).isEmpty();
        verify(embeddings, never()).embedQuery(any());
    }

    @Test
    void nhieuTaiLieuMoiTaiLieuToiDaBaDoan() {
        chunks("m1", 0.99f, 0.98f, 0.97f, 0.96f, 0.95f);
        var second = document(userId);
        store.replace(second, List.of(new TextChunk(9, 0, "đoạn hai", 2), new TextChunk(10, 1, "lạc đề", 2)),
                List.of(new float[] {0.6f, 0.8f}, new float[] {0, 1}), "m1");

        var matches = retrieval.retrieve(userId, List.of(document.getId(), second.getId()), "hỏi");

        assertThat(matches).extracting(Match::pageNumber).containsExactly(1, 2, 3, 9);
        assertThat(matches.get(3).documentId()).isEqualTo(second.getId());
        verify(embeddings, org.mockito.Mockito.times(1)).embedQuery("hỏi");
    }

    @Test
    void nhieuTaiLieuCoCaCuaNguoiKhacThiBao404() {
        chunks("m1", 0.9f);
        var theirs = document(user().getId());

        assertThatThrownBy(() -> retrieval.retrieve(userId, List.of(document.getId(), theirs.getId()), "hỏi"))
                .isInstanceOf(ApiException.class);
        verify(embeddings, never()).embedQuery(any());
    }
}
