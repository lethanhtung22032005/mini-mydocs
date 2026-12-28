package com.minimydocs.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.processing.ChunkStore;
import com.minimydocs.processing.TextChunk;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class SearchApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired ChunkStore store;
    @MockitoBean EmbeddingService embeddings;

    record Account(long id, String bearer) {}

    @BeforeEach
    void model() {
        when(embeddings.model()).thenReturn("m1");
        when(embeddings.embedQuery("hợp đồng")).thenReturn(new float[] {1, 0});
    }

    private Account account() throws Exception {
        var email = "s" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private Document document(Account owner, String title, DocumentStatus status) {
        var d = new Document();
        d.setUser(users.getReferenceById(owner.id()));
        d.setTitle(title);
        d.setOriginalName(title + ".pdf");
        d.setStoragePath(owner.id() + "/" + UUID.randomUUID() + ".pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256(UUID.randomUUID().toString().replace("-", "").repeat(2));
        d.setStatus(status);
        return documents.save(d);
    }

    /** Mỗi phần tử là cosine của đoạn (trang i+1) với câu hỏi {1,0}. */
    private void chunks(Document d, String text, float... scores) {
        var pieces = new java.util.ArrayList<TextChunk>();
        var vectors = new java.util.ArrayList<float[]>();
        for (int i = 0; i < scores.length; i++) {
            pieces.add(new TextChunk(i + 1, i, text + " " + scores[i], 2));
            vectors.add(new float[] {3 * scores[i], 3 * (float) Math.sqrt(1 - scores[i] * scores[i])});
        }
        store.replace(d, pieces, vectors, "m1");
    }

    private MockHttpServletRequestBuilder search(String q) {
        return get("/api/search").param("q", q);
    }

    private JsonNode call(MockHttpServletRequestBuilder request, Account a) throws Exception {
        return json.readTree(mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse()
                .getContentAsByteArray());
    }

    private int status(MockHttpServletRequestBuilder request, Account a) throws Exception {
        return mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(search("hợp đồng")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void traDoanTheoDiemGiamDanTrenNhieuTaiLieu() throws Exception {
        var a = account();
        var first = document(a, "Hợp đồng thuê", DocumentStatus.READY);
        var second = document(a, "Biên bản", DocumentStatus.READY);
        chunks(first, "thuê nhà", 0.9f, 0.6f);
        chunks(second, "bàn giao", 0.8f);

        var body = call(search("hợp đồng"), a);

        var results = body.path("results");
        assertThat(results).hasSize(3);
        assertThat(results.get(0).path("documentId").asLong()).isEqualTo(first.getId());
        assertThat(results.get(0).path("title").asText()).isEqualTo("Hợp đồng thuê");
        assertThat(results.get(0).path("pageNumber").asInt()).isEqualTo(1);
        assertThat(results.get(0).path("snippet").asText()).isEqualTo("thuê nhà 0.9");
        assertThat(results.get(0).path("score").asDouble()).isBetween(0.89, 0.91);
        assertThat(results.get(1).path("documentId").asLong()).isEqualTo(second.getId());
        assertThat(results.get(2).path("pageNumber").asInt()).isEqualTo(2);
        assertThat(body.path("query").asText()).isEqualTo("hợp đồng");
    }

    @Test
    void khongThayTaiLieuCuaNguoiKhac() throws Exception {
        var a = account();
        var b = account();
        chunks(document(b, "Của B", DocumentStatus.READY), "bí mật", 0.99f);

        assertThat(call(search("hợp đồng"), a).path("results")).isEmpty();
    }

    @Test
    void chiTimTaiLieuSanSang() throws Exception {
        var a = account();
        chunks(document(a, "Đang xử lý", DocumentStatus.PROCESSING), "x", 0.9f);
        chunks(document(a, "Lỗi", DocumentStatus.FAILED), "y", 0.9f);

        assertThat(call(search("hợp đồng"), a).path("results")).isEmpty();
    }

    @Test
    void boDuoiNguongVaKhongGoiGeminiKhiKhongCoChunk() throws Exception {
        var a = account();
        assertThat(call(search("hợp đồng"), a).path("results")).isEmpty();
        verify(embeddings, never()).embedQuery(any());

        chunks(document(a, "T", DocumentStatus.READY), "xa", 0.3f);
        assertThat(call(search("hợp đồng"), a).path("results")).isEmpty();
    }

    @Test
    void moiTaiLieuToiDaBaDoanVaCoGioiHanSoKetQua() throws Exception {
        var a = account();
        chunks(document(a, "Một", DocumentStatus.READY), "a", 0.99f, 0.98f, 0.97f, 0.96f);
        chunks(document(a, "Hai", DocumentStatus.READY), "b", 0.95f, 0.94f);

        assertThat(call(search("hợp đồng"), a).path("results")).hasSize(5);
        assertThat(call(search("hợp đồng").param("limit", "2"), a).path("results")).hasSize(2);
    }

    @Test
    void trichPhanKhopVoiTuKhoa() throws Exception {
        var a = account();
        chunks(document(a, "Dài", DocumentStatus.READY),
                "Tiền nước theo đồng hồ. ".repeat(20) + "Hợp đồng hết hạn sau một năm. " + "Điều khoản chung. ".repeat(20), 0.9f);

        var snippet = call(search("hợp đồng"), a).path("results").get(0).path("snippet").asText();

        assertThat(snippet).startsWith("…Hợp đồng hết hạn").endsWith("…");
    }

    @Test
    void trichDanDaiBiCat() throws Exception {
        var a = account();
        chunks(document(a, "Dài", DocumentStatus.READY), "x".repeat(2000), 0.9f);

        var snippet = call(search("hợp đồng"), a).path("results").get(0).path("snippet").asText();

        assertThat(snippet.length()).isLessThanOrEqualTo(301);
        assertThat(snippet).endsWith("…");
    }

    @Test
    void thamSoSaiTra400() throws Exception {
        var a = account();
        assertThat(status(get("/api/search"), a)).isEqualTo(400);
        assertThat(status(search("   "), a)).isEqualTo(400);
        assertThat(status(search("x".repeat(501)), a)).isEqualTo(400);
        assertThat(status(search("hợp đồng").param("limit", "0"), a)).isEqualTo(400);
        assertThat(status(search("hợp đồng").param("limit", "21"), a)).isEqualTo(400);
        assertThat(status(search("hợp đồng").param("limit", "abc"), a)).isEqualTo(400);
        verify(embeddings, never()).embedQuery(any());
    }

    @Test
    void aiLoiTra503() throws Exception {
        var a = account();
        chunks(document(a, "T", DocumentStatus.READY), "x", 0.9f);
        when(embeddings.embedQuery("hợp đồng")).thenThrow(new AiUnavailableException("bận"));

        var response = mvc.perform(search("hợp đồng").header("Authorization", a.bearer())).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(json.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("AI_UNAVAILABLE");
    }

    @Test
    void quaBaMuoiLanMotPhutThiTra429() throws Exception {
        var a = account();
        for (int i = 0; i < 30; i++) {
            assertThat(status(search("hợp đồng"), a)).isEqualTo(200);
        }
        var response = mvc.perform(search("hợp đồng").header("Authorization", a.bearer())).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(json.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("SEARCH_LIMIT");
        assertThat(status(search("hợp đồng"), account())).isEqualTo(200); // người khác không bị ảnh hưởng
    }

    @Test
    void cauSaiKhongTinhVaoGioiHan() throws Exception {
        var a = account();
        for (int i = 0; i < 40; i++) status(search(" "), a);
        assertThat(status(search("hợp đồng"), a)).isEqualTo(200);
    }

    @Test
    void haiNguoiCoDoanGiongNhauMoiNguoiChiThayCuaMinhDuDiemCuaNguoiKiaCaoHon() throws Exception {
        var a = account();
        var b = account();
        chunks(document(a, "Của A", DocumentStatus.READY), "a", 0.7f);
        chunks(document(b, "Của B", DocumentStatus.READY), "b", 0.99f, 0.98f);

        var seenByA = call(search("hợp đồng"), a).path("results");
        var seenByB = call(search("hợp đồng"), b).path("results");

        assertThat(seenByA).hasSize(1);
        assertThat(seenByA.get(0).path("title").asText()).isEqualTo("Của A");
        assertThat(seenByB).hasSize(2);
        assertThat(seenByB.findValuesAsText("title")).containsOnly("Của B");
    }

    @Test
    void vectorCuaModelKhacBiBoVaKhongGoiGemini() throws Exception {
        var a = account();
        var d = document(a, "Cũ", DocumentStatus.READY);
        store.replace(d, List.of(new TextChunk(1, 0, "cũ", 2)), List.of(new float[] {1, 0}), "model-cu");

        assertThat(call(search("hợp đồng"), a).path("results")).isEmpty();
        verify(embeddings, never()).embedQuery(any());
    }

    @Test
    void taiLieuDaXoaKhongConTrongKetQua() throws Exception {
        var a = account();
        var keep = document(a, "Giữ", DocumentStatus.READY);
        var gone = document(a, "Xóa", DocumentStatus.READY);
        chunks(keep, "k", 0.8f);
        chunks(gone, "g", 0.9f);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/documents/" + gone.getId())
                .header("Authorization", a.bearer()));

        var results = call(search("hợp đồng"), a).path("results");

        assertThat(results).hasSize(1);
        assertThat(results.get(0).path("documentId").asLong()).isEqualTo(keep.getId());
    }

    @Test
    void diemBangNhauThiThuTuOnDinh() throws Exception {
        var a = account();
        chunks(document(a, "Một", DocumentStatus.READY), "x", 0.8f);
        chunks(document(a, "Hai", DocumentStatus.READY), "x", 0.8f);

        var first = call(search("hợp đồng"), a).path("results").findValuesAsText("documentId");
        var second = call(search("hợp đồng"), a).path("results").findValuesAsText("documentId");

        assertThat(first).hasSize(2).isEqualTo(second);
    }
}
