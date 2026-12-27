package com.minimydocs.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AnswerGenerator;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Phiên hỏi đáp trên nhiều tài liệu hoặc một danh mục (FR-CHAT-11). */
@SpringBootTest
@AutoConfigureMockMvc
class ChatScopeApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RetrievalService retrieval;
    @MockitoBean AnswerGenerator generator;

    String a;

    record Reply(int status, JsonNode body) {}

    @BeforeEach
    void chuanBi() throws Exception {
        a = account();
    }

    private String account() throws Exception {
        var email = "s" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        call(post("/api/auth/register"), null, Map.of("email", email, "fullName", "An", "password", "Matkhau123"));
        return "Bearer " + call(post("/api/auth/login"), null, Map.of("email", email, "password", "Matkhau123"))
                .body().path("accessToken").asText();
    }

    private long document(String bearer, String name) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", name, "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", bearer)).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = 'READY' where id = ?", id);
        return id;
    }

    private long category(String bearer, String name) throws Exception {
        return call(post("/api/categories"), bearer, Map.of("name", name, "color", "#4F46E5")).body().path("id")
                .asLong();
    }

    private Reply call(MockHttpServletRequestBuilder request, String bearer, Object body) throws Exception {
        if (bearer != null) request.header("Authorization", bearer);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var response = mvc.perform(request).andReturn().getResponse();
        var bytes = response.getContentAsByteArray();
        return new Reply(response.getStatus(), bytes.length == 0 ? null : json.readTree(bytes));
    }

    private Reply start(Object body) throws Exception {
        return call(post("/api/chat/sessions"), a, body);
    }

    private Reply ask(long session) throws Exception {
        return call(post("/api/chat/sessions/" + session + "/messages"), a, Map.of("question", "Giá thuê?"));
    }

    private void found(long... documentIds) {
        var matches = java.util.stream.IntStream.range(0, documentIds.length)
                .mapToObj(i -> new Match((long) i, documentIds[i], i + 2, "đoạn " + i, 0.9))
                .toList();
        when(retrieval.retrieve(any(Long.class), anyList(), anyString())).thenReturn(matches);
        when(generator.answer(anyString(), anyList(), anyList(), anyString()))
                .thenReturn(new AnswerGenerator.Answer("Theo [1] và [2].", List.of(1, 2), false));
    }

    @Test
    void nhieuTaiLieuTraLoiKemTenTaiLieuVaTrangTungNguon() throws Exception {
        long one = document(a, "Một.pdf");
        long two = document(a, "Hai.pdf");
        var created = start(Map.of("documentIds", List.of(one, two, one)));
        assertThat(created.status()).isEqualTo(201);
        long session = created.body().path("sessionId").asLong();
        found(two, one);

        var reply = ask(session);

        assertThat(reply.status()).isEqualTo(200);
        var sources = reply.body().path("citations");
        assertThat(sources.get(0).path("documentTitle").asText()).isEqualTo("Hai");
        assertThat(sources.get(0).path("page").asInt()).isEqualTo(2);
        assertThat(sources.get(1).path("documentId").asLong()).isEqualTo(one);
        verify(retrieval).retrieve(any(Long.class), org.mockito.ArgumentMatchers.eq(List.of(one, two)),
                anyString());
        var info = call(get("/api/chat/sessions"), a, null).body().get(0);
        assertThat(info.path("scope").asText()).isEqualTo("MULTI");
        assertThat(info.path("scopeName").asText()).isEqualTo("2 tài liệu");
        assertThat(info.path("documentId").isNull()).isTrue();
        assertThat(call(get("/api/chat/sessions/" + session), a, null).body().path("messages")).hasSize(2);
    }

    @Test
    void danhMucHoiTrenTaiLieuSanSangDangNamTrongDo() throws Exception {
        long category = category(a, "Hợp đồng");
        long inside = document(a, "Trong.pdf");
        long processing = document(a, "Đang xử lý.pdf");
        document(a, "Ngoài.pdf");
        jdbc.update("update documents set category_id = ? where id in (?, ?)", category, inside, processing);
        jdbc.update("update documents set status = 'PROCESSING' where id = ?", processing);
        var created = start(Map.of("categoryId", category));
        assertThat(created.status()).isEqualTo(201);
        long session = created.body().path("sessionId").asLong();
        long later = document(a, "Thêm sau.pdf");
        jdbc.update("update documents set category_id = ? where id = ?", category, later);
        found(inside, later);

        assertThat(ask(session).status()).isEqualTo(200);

        verify(retrieval).retrieve(any(Long.class), org.mockito.ArgumentMatchers.eq(List.of(inside, later)),
                anyString());
        assertThat(call(get("/api/chat/sessions"), a, null).body().get(0).path("scopeName").asText())
                .isEqualTo("Danh mục: Hợp đồng");

        // xóa danh mục: lịch sử còn, nhưng không hỏi tiếp được
        assertThat(call(delete("/api/categories/" + category), a, null).status()).isEqualTo(204);
        var refused = ask(session);
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.body().path("code").asText()).isEqualTo("SCOPE_EMPTY");
        assertThat(call(get("/api/chat/sessions/" + session), a, null).body().path("messages")).hasSize(2);
    }

    @Test
    void xoaHetTaiLieuTrongPhamViThiKhongHoiDuoc() throws Exception {
        long one = document(a, "Một.pdf");
        long session = start(Map.of("documentIds", List.of(one))).body().path("sessionId").asLong();

        call(delete("/api/documents/" + one), a, null);

        assertThat(ask(session).body().path("code").asText()).isEqualTo("SCOPE_EMPTY");
    }

    @Test
    void toanBoThuVienHoiTrenMoiTaiLieuSanSangKeCaTaiLieuTaiSau() throws Exception {
        long one = document(a, "Một.pdf");
        var created = start(Map.of("library", true));
        assertThat(created.status()).isEqualTo(201);
        long session = created.body().path("sessionId").asLong();
        long later = document(a, "Thêm sau.pdf");
        when(retrieval.retrieveLibrary(any(Long.class), anyString())).thenReturn(List.of(
                new Match(1L, later, 3, "đoạn sau", 0.9), new Match(2L, one, 1, "đoạn đầu", 0.8)));
        when(generator.answer(anyString(), anyList(), anyList(), anyString()))
                .thenReturn(new AnswerGenerator.Answer("Theo [1] và [2].", List.of(1, 2), false));

        var reply = ask(session);

        assertThat(reply.status()).isEqualTo(200);
        var sources = reply.body().path("citations");
        assertThat(sources.get(0).path("documentTitle").asText()).isEqualTo("Thêm sau");
        assertThat(sources.get(1).path("documentId").asLong()).isEqualTo(one);
        verify(retrieval).retrieveLibrary(any(Long.class), org.mockito.ArgumentMatchers.eq("Giá thuê?"));
        var info = call(get("/api/chat/sessions"), a, null).body().get(0);
        assertThat(info.path("scope").asText()).isEqualTo("LIBRARY");
        assertThat(info.path("scopeName").asText()).isEqualTo("Toàn bộ thư viện");
    }

    @Test
    void thuVienChuaCoTaiLieuSanSangThiKhongTaoVaKhongHoiDuoc() throws Exception {
        long processing = document(a, "p.pdf");
        jdbc.update("update documents set status = 'PROCESSING' where id = ?", processing);

        var refused = start(Map.of("library", true));
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.body().path("code").asText()).isEqualTo("SCOPE_EMPTY");

        jdbc.update("update documents set status = 'READY' where id = ?", processing);
        long session = start(Map.of("library", true)).body().path("sessionId").asLong();
        call(delete("/api/documents/" + processing), a, null);
        assertThat(ask(session).body().path("code").asText()).isEqualTo("SCOPE_EMPTY");
    }

    @Test
    void thuVienKhongCoDoanNaoDatNguongThiKhongGoiAiVaBaoKhongCoTrongThuVien() throws Exception {
        document(a, "Một.pdf");
        long session = start(Map.of("library", true)).body().path("sessionId").asLong();
        when(retrieval.retrieveLibrary(any(Long.class), anyString())).thenReturn(List.of());

        var reply = ask(session);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.body().path("answer").asText()).isEqualTo("Không tìm thấy thông tin này trong thư viện.");
        org.mockito.Mockito.verifyNoInteractions(generator);
    }

    @Test
    void nguoiKhacKhongHoiDuocVaoPhienThuVien() throws Exception {
        document(a, "Một.pdf");
        long session = start(Map.of("library", true)).body().path("sessionId").asLong();
        var b = account();
        document(b, "b.pdf");

        var reply = call(post("/api/chat/sessions/" + session + "/messages"), b, Map.of("question", "Giá thuê?"));

        assertThat(reply.status()).isEqualTo(404);
        org.mockito.Mockito.verifyNoInteractions(retrieval);
    }

    @Test
    void phamViThuVienKhongGhepVoiPhamViKhac() throws Exception {
        long mine = document(a, "a.pdf");
        assertThat(start(Map.of("library", true, "documentIds", List.of(mine))).status()).isEqualTo(400);
        assertThat(start(Map.of("library", true, "categoryId", 1)).status()).isEqualTo(400);
        assertThat(start(Map.of("library", false)).status()).isEqualTo(400);
    }

    @Test
    void phamViSaiHoacCuaNguoiKhacBiTuChoi() throws Exception {
        long mine = document(a, "a.pdf");
        var b = account();
        long theirs = document(b, "b.pdf");
        long theirCategory = category(b, "Của B");
        long processing = document(a, "p.pdf");
        jdbc.update("update documents set status = 'PROCESSING' where id = ?", processing);
        var many = java.util.stream.LongStream.rangeClosed(1, 21).boxed().toList();

        assertThat(start(Map.of("documentIds", List.of(mine, theirs))).status()).isEqualTo(404);
        assertThat(start(Map.of("categoryId", theirCategory)).status()).isEqualTo(404);
        assertThat(start(Map.of("documentIds", List.of(mine, processing))).status()).isEqualTo(409);
        assertThat(start(Map.of()).status()).isEqualTo(400);
        assertThat(start(Map.of("documentIds", List.of())).status()).isEqualTo(400);
        assertThat(start(Map.of("documentIds", many)).status()).isEqualTo(400);
        assertThat(start(Map.of("documentIds", List.of(mine), "categoryId", 1)).status()).isEqualTo(400);
        assertThat(start(java.util.Collections.singletonMap("documentIds", java.util.Arrays.asList(mine, null)))
                .status()).isEqualTo(400);
        assertThat(call(get("/api/chat/sessions"), a, null).body()).isEmpty();
    }
}
