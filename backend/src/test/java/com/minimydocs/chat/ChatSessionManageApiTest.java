package com.minimydocs.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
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

/** Nhiều phiên chat cho một tài liệu (FR-CHAT-10). */
@SpringBootTest
@AutoConfigureMockMvc
class ChatSessionManageApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RetrievalService retrieval; // không có đoạn liên quan: trả "không tìm thấy", không gọi Gemini

    String a;
    long documentId;

    record Reply(int status, JsonNode body) {}

    @BeforeEach
    void chuanBi() throws Exception {
        when(retrieval.retrieve(anyLong(), anyLong(), any())).thenReturn(List.of());
        a = account();
        documentId = document(a);
    }

    private String account() throws Exception {
        var email = "s" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        call(post("/api/auth/register"), null,
                Map.of("email", email, "fullName", "An", "password", "Matkhau123"));
        return "Bearer " + call(post("/api/auth/login"), null, Map.of("email", email, "password", "Matkhau123"))
                .body().path("accessToken").asText();
    }

    private long document(String bearer) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "Hợp đồng.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", bearer)).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = 'READY' where id = ?", id);
        return id;
    }

    private Reply call(MockHttpServletRequestBuilder request, String bearer, Object body) throws Exception {
        if (bearer != null) request.header("Authorization", bearer);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var response = mvc.perform(request).andReturn().getResponse();
        var bytes = response.getContentAsByteArray();
        return new Reply(response.getStatus(), bytes.length == 0 ? null : json.readTree(bytes));
    }

    private long create() throws Exception {
        var reply = call(post("/api/documents/" + documentId + "/chat/sessions"), a, null);
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().path("sessionId").asLong();
    }

    private void ask(long sessionId, String question) throws Exception {
        assertThat(call(post("/api/chat/sessions/" + sessionId + "/messages"), a, Map.of("question", question))
                .status()).isEqualTo(200);
    }

    private JsonNode list() throws Exception {
        return call(get("/api/chat/sessions").param("documentId", "" + documentId), a, null).body();
    }

    private long opened() throws Exception {
        return call(get("/api/documents/" + documentId + "/chat"), a, null).body().path("sessionId").asLong();
    }

    @Test
    void tenPhienLayTuCauHoiDauVaPhienMoiNhatDungDau() throws Exception {
        long first = opened();
        ask(first, "Thời hạn\nbao lâu?");
        long second = create();
        assertThat(second).isNotEqualTo(first);
        ask(second, "😀".repeat(150));
        ask(second, "Câu hai không đổi tên");

        var sessions = list();
        assertThat(sessions).hasSize(2);
        assertThat(sessions.get(0).path("sessionId").asLong()).isEqualTo(second);
        assertThat(sessions.get(0).path("title").asText()).isEqualTo("😀".repeat(100));
        assertThat(sessions.get(0).path("documentId").asLong()).isEqualTo(documentId);
        assertThat(sessions.get(1).path("title").asText()).isEqualTo("Thời hạn bao lâu?");
        assertThat(opened()).isEqualTo(second);

        ask(first, "Hỏi tiếp phiên cũ");
        assertThat(list().get(0).path("sessionId").asLong()).isEqualTo(first);
        assertThat(opened()).isEqualTo(first);
    }

    @Test
    void phienTrongThiDungLaiChuKhongTaoThem() throws Exception {
        long first = opened();
        assertThat(create()).isEqualTo(first);
        ask(first, "Hỏi");
        long second = create();
        assertThat(create()).isEqualTo(second);
        assertThat(list()).hasSize(2);
        assertThat(list().get(0).path("title").isNull()).isTrue();
    }

    @Test
    void moLaiDoiTenVaXoa() throws Exception {
        long first = opened();
        ask(first, "Câu của phiên một");
        long second = create();
        ask(second, "Câu của phiên hai");

        var reopened = call(get("/api/chat/sessions/" + first), a, null);
        assertThat(reopened.body().path("messages").get(0).path("answer").asText()).isEqualTo("Câu của phiên một");

        var renamed = call(patch("/api/chat/sessions/" + first), a, Map.of("title", "  Hợp đồng ​ thuê  "));
        assertThat(renamed.status()).isEqualTo(200);
        assertThat(renamed.body().path("title").asText()).isEqualTo("Hợp đồng thuê");
        for (var bad : new String[] {"   ", "x".repeat(101)}) {
            assertThat(call(patch("/api/chat/sessions/" + first), a, Map.of("title", bad)).status()).isEqualTo(400);
        }

        assertThat(call(delete("/api/chat/sessions/" + first), a, null).status()).isEqualTo(204);
        assertThat(call(get("/api/chat/sessions/" + first), a, null).status()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select count(*) from chat_messages where session_id = ?", Integer.class, first))
                .isZero();
        assertThat(list()).hasSize(1);
    }

    @Test
    void nguoiKhacNhan404VaKhongThayPhienNao() throws Exception {
        long sessionId = opened();
        var b = account();

        assertThat(call(get("/api/chat/sessions/" + sessionId), b, null).status()).isEqualTo(404);
        assertThat(call(patch("/api/chat/sessions/" + sessionId), b, Map.of("title", "x")).status()).isEqualTo(404);
        assertThat(call(delete("/api/chat/sessions/" + sessionId), b, null).status()).isEqualTo(404);
        assertThat(call(post("/api/documents/" + documentId + "/chat/sessions"), b, null).status()).isEqualTo(404);
        assertThat(call(get("/api/chat/sessions").param("documentId", "" + documentId), b, null).status())
                .isEqualTo(404);
        assertThat(call(get("/api/chat/sessions"), b, null).body()).isEmpty();
        assertThat(call(get("/api/chat/sessions"), a, null).body()).hasSize(1);
        assertThat(call(get("/api/chat/sessions"), null, null).status()).isEqualTo(401);
    }

    @Test
    void taiLieuChuaSanSangThiKhongTaoPhien() throws Exception {
        jdbc.update("update documents set status = 'PROCESSING' where id = ?", documentId);

        assertThat(call(post("/api/documents/" + documentId + "/chat/sessions"), a, null).status()).isEqualTo(409);
    }

    @Test
    void phienDaDoiTenKhongBiDungLaiLamPhienMoi() throws Exception {
        long first = opened();
        call(patch("/api/chat/sessions/" + first), a, Map.of("title", "Của tôi"));

        assertThat(create()).isNotEqualTo(first);
    }

    @Test
    void doiTenKhongDoiThuTuConDungLaiPhienRongThiDuaLenDau() throws Exception {
        long first = opened();
        ask(first, "Một");
        long empty = create();
        ask(first, "Hai");

        call(patch("/api/chat/sessions/" + empty), a, Map.of("title", "Tên tạm"));
        assertThat(list().get(0).path("sessionId").asLong()).isEqualTo(first);

        jdbc.update("update chat_sessions set title = null where id = ?", empty);
        assertThat(create()).isEqualTo(empty);
        assertThat(opened()).isEqualTo(empty);
    }

    @Test
    void doiTenDemTheoKyTuNhinThayKeCaEmoji() throws Exception {
        long first = opened();

        assertThat(call(patch("/api/chat/sessions/" + first), a, Map.of("title", "😀".repeat(100))).status())
                .isEqualTo(200);
        assertThat(call(patch("/api/chat/sessions/" + first), a, Map.of("title", "😀".repeat(101))).status())
                .isEqualTo(400);
    }

    @Test
    void migrationV3BuTenVaThoiDiemChoPhienCu() throws Exception {
        long first = opened();
        ask(first, "Thời hạn\n  bao lâu?");
        ask(first, "Câu sau");
        jdbc.update("update chat_sessions set title = null, updated_at = '2000-01-01' where id = ?", first);
        long empty = create();

        var sql = new org.springframework.core.io.ClassPathResource("db/migration/V3__bu_ten_phien_cu.sql")
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        jdbc.execute(sql);

        assertThat(jdbc.queryForObject("select title from chat_sessions where id = ?", String.class, first))
                .isEqualTo("Thời hạn bao lâu?");
        assertThat(jdbc.queryForObject("select count(*) from chat_sessions s where s.id = ? and s.updated_at = "
                + "(select max(created_at) from chat_messages m where m.session_id = s.id)", Integer.class, first))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select title from chat_sessions where id = ?", String.class, empty)).isNull();
    }
}
