package com.minimydocs.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.MySqlTest;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.processing.ChunkStore;
import com.minimydocs.processing.TextChunk;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Cache vector theo tài liệu: đỡ đọc lại CSDL nhưng không bao giờ trả kết quả cũ hay của người khác. */
@SpringBootTest
class VectorCacheTest extends MySqlTest {
    @Autowired RetrievalService retrieval;
    @Autowired ChunkStore store;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @MockitoSpyBean DocumentChunkRepository chunks;
    @MockitoBean EmbeddingService embeddings;

    User user;
    Document document;

    @BeforeEach
    void duLieu() {
        user = user();
        document = document(user);
        when(embeddings.model()).thenReturn("m1");
        when(embeddings.embedQuery("hỏi")).thenReturn(new float[] {1, 0});
        put("bản đầu", "m1");
    }

    private void put(String content, String model) {
        store.replace(document, List.of(new TextChunk(1, 0, content, 2)), List.of(new float[] {2, 0}), model);
    }

    private List<String> ask() {
        return retrieval.retrieve(user.getId(), document.getId(), "hỏi").stream().map(Match::content).toList();
    }

    private List<String> search(User who) {
        return retrieval.searchLibrary(who.getId(), "hỏi", 10).stream().map(Match::content).toList();
    }

    @Test
    void hoiLaiKhongDocLaiVectorVaKhongTaiNoiDungMoiDoan() {
        assertThat(ask()).containsExactly("bản đầu");
        assertThat(ask()).containsExactly("bản đầu");
        assertThat(search(user)).containsExactly("bản đầu"); // tìm thư viện dùng chung cache

        verify(chunks, times(1)).findVectors(any(), any(), any());
        verify(chunks, never()).findByDocumentIdAndDocumentUserIdOrderByChunkIndex(any(), any());
    }

    @Test
    void xuLyLaiThiDungVectorMoi() {
        ask();
        put("bản hai", "m1");

        assertThat(ask()).containsExactly("bản hai");
        assertThat(search(user)).containsExactly("bản hai");
    }

    /** Xử lý lại xong đúng lúc đang chờ Gemini tính vector câu hỏi: không được báo "không tìm thấy" sai. */
    @Test
    void xuLyLaiTrongLucDangHoiThiVanCoKetQua() {
        when(embeddings.embedQuery("hỏi")).thenAnswer(call -> {
            put("bản hai", "m1");
            return new float[] {1, 0};
        });

        assertThat(ask()).containsExactly("bản hai");
        assertThat(search(user)).containsExactly("bản hai");
        verify(embeddings, times(2)).embedQuery("hỏi"); // mỗi câu hỏi chỉ gọi Gemini một lần
    }

    @Test
    void truyVanVectorTuLocTheoNguoiDung() {
        var ids = List.of(document.getId());
        long other = user().getId();

        assertThat(chunks.findStamps(ids, user.getId())).hasSize(1);
        assertThat(chunks.findStamps(ids, other)).isEmpty();
        assertThat(chunks.findVectors(ids, user.getId(), "m1")).hasSize(1);
        assertThat(chunks.findVectors(ids, other, "m1")).isEmpty();
    }

    @Test
    void doiModelThiKhongDungVectorCuaModelCu() {
        ask();
        when(embeddings.model()).thenReturn("m2");
        assertThat(ask()).isEmpty();

        put("model hai", "m2");
        assertThat(ask()).containsExactly("model hai");
    }

    @Test
    void daCacheVanKhongLoSangNguoiKhac() {
        ask();
        var other = user();

        assertThat(search(other)).isEmpty();
        assertThatThrownBy(() -> retrieval.retrieve(other.getId(), document.getId(), "hỏi"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void taiLieuKhongConSanSangHoacBiXoaThiKhongTimThay() {
        assertThat(search(user)).containsExactly("bản đầu");
        document.setStatus(DocumentStatus.PROCESSING);
        document = documents.save(document);
        assertThat(search(user)).isEmpty();

        documents.delete(document);
        assertThat(search(user)).isEmpty();
        assertThatThrownBy(this::ask).isInstanceOf(ApiException.class);
    }

    private User user() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("A");
        user.setPasswordHash("x");
        return users.save(user);
    }

    private Document document(User owner) {
        var d = new Document();
        d.setUser(owner);
        d.setTitle("t");
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/t.pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256("a".repeat(64));
        d.setStatus(DocumentStatus.READY);
        return documents.save(d);
    }
}
