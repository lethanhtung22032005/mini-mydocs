package com.minimydocs.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ChatSessionApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired ChatMessageRepository messages;
    @Autowired ChatSessionRepository sessions;
    @Autowired MessageCitationRepository citations;
    @Autowired JdbcTemplate jdbc;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "c" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        return new Account(users.findByEmail(email).orElseThrow().getId(),
                "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText());
    }

    private long document(Account a, String status) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "Hợp đồng.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", a.bearer())).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = ? where id = ?", status, id);
        return id;
    }

    private MockHttpServletResponse open(Account a, long documentId) throws Exception {
        return mvc.perform(get("/api/documents/" + documentId + "/chat").header("Authorization", a.bearer()))
                .andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void moLanDauTaoPhienVaLanSauDungLaiPhienDo() throws Exception {
        var a = account();
        var id = document(a, "READY");

        var first = body(open(a, id));
        var second = body(open(a, id));

        assertThat(first.path("sessionId").asLong()).isPositive().isEqualTo(second.path("sessionId").asLong());
        assertThat(first.path("messages").isArray()).isTrue();
        assertThat(first.path("messages")).isEmpty();
    }

    @Test
    void traLichSuTheoThuTuKemNguon() throws Exception {
        var a = account();
        var id = document(a, "READY");
        var session = sessions.findById(body(open(a, id)).path("sessionId").asLong()).orElseThrow();

        var question = new ChatMessage();
        question.setSession(session);
        question.setRole(MessageRole.USER);
        question.setContent("Thời hạn bao lâu?");
        messages.save(question);
        var answer = new ChatMessage();
        answer.setSession(session);
        answer.setRole(MessageRole.ASSISTANT);
        answer.setContent("12 tháng [1]");
        messages.save(answer);
        var citation = new MessageCitation();
        citation.setMessage(answer);
        citation.setSourceNo(1);
        citation.setDocument(documents.findById(id).orElseThrow());
        citation.setPageNumber(2);
        citation.setExcerpt("Thời hạn 12 tháng");
        citation.setScore(0.8);
        citations.save(citation);

        var history = body(open(a, id)).path("messages");

        assertThat(history).hasSize(2);
        assertThat(history.get(0).path("role").asText()).isEqualTo("USER");
        assertThat(history.get(0).path("answer").asText()).isEqualTo("Thời hạn bao lâu?");
        assertThat(history.get(0).path("citations")).isEmpty();
        var source = history.get(1).path("citations").get(0);
        assertThat(history.get(1).path("messageId").asLong()).isEqualTo(answer.getId());
        assertThat(history.get(1).path("notFound").asBoolean()).isFalse();
        assertThat(history.get(1).path("createdAt").asText()).isNotBlank();
        assertThat(source.path("sourceNo").asInt()).isEqualTo(1);
        assertThat(source.path("documentId").asLong()).isEqualTo(id);
        assertThat(source.path("documentTitle").asText()).isEqualTo("Hợp đồng");
        assertThat(source.path("page").asInt()).isEqualTo(2);
        assertThat(source.path("excerpt").asText()).isEqualTo("Thời hạn 12 tháng");
        assertThat(source.path("score").asDouble()).isEqualTo(0.8);
    }

    @Test
    void chuaReadyThi409VaTaiLieuNguoiKhacThi404() throws Exception {
        var a = account();
        var id = document(a, "PROCESSING");
        var notReady = open(a, id);
        assertThat(notReady.getStatus()).isEqualTo(409);
        assertThat(body(notReady).path("code").asText()).isEqualTo("DOCUMENT_NOT_READY");

        jdbc.update("update documents set status = 'READY' where id = ?", id);
        assertThat(open(account(), id).getStatus()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select count(*) from chat_sessions where document_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void moSongSongChiTaoMotPhien() throws Exception {
        var a = account();
        var id = document(a, "READY");
        var pool = Executors.newFixedThreadPool(8);
        try {
            var calls = new ArrayList<java.util.concurrent.Callable<Integer>>();
            for (int i = 0; i < 16; i++) calls.add(() -> open(a, id).getStatus());
            for (var result : pool.invokeAll(calls)) assertThat(result.get()).isEqualTo(200);
        } finally {
            pool.shutdown();
        }
    }
}
