package com.minimydocs.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.Summary;
import com.minimydocs.ai.SummaryRepository;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.chat.ChatMessage;
import com.minimydocs.chat.ChatMessageRepository;
import com.minimydocs.chat.ChatSession;
import com.minimydocs.chat.ChatSessionRepository;
import com.minimydocs.chat.MessageRole;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DashboardApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired SummaryRepository summaries;
    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired JdbcTemplate jdbc;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "d" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private JsonNode call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            Account a) throws Exception {
        return json.readTree(mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse()
                .getContentAsByteArray());
    }

    private long upload(Account a, String name, Long categoryId) throws Exception {
        var content = ("%PDF-1.4 " + UUID.randomUUID()).getBytes(StandardCharsets.US_ASCII);
        var request = multipart("/api/documents")
                .file(new MockMultipartFile("file", name + ".pdf", "application/pdf", content));
        if (categoryId != null) {
            request.param("categoryId", String.valueOf(categoryId));
        }
        return call(request, a).path("id").asLong();
    }

    private void status(long documentId, DocumentStatus status) {
        var document = documents.findById(documentId).orElseThrow();
        document.setStatus(status);
        documents.saveAndFlush(document);
    }

    private void summarize(long documentId) {
        var summary = new Summary();
        summary.setDocument(documents.findById(documentId).orElseThrow());
        summary.setLanguage("vi");
        summary.setOverview("Tổng quan");
        summary.setKeyPoints(List.of());
        summary.setKeywords(List.of());
        summary.setModel("m");
        summary.setPromptVersion("v1");
        summaries.saveAndFlush(summary);
    }

    private long say(ChatSession session, MessageRole role) {
        var message = new ChatMessage();
        message.setSession(session);
        message.setRole(role);
        message.setContent("x");
        return messages.saveAndFlush(message).getId();
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/dashboard")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void nguoiMoiThiTatCaBangKhong() throws Exception {
        var body = call(get("/api/dashboard"), account());

        for (var field : List.of("totalDocuments", "readyDocuments", "failedDocuments", "usedBytes",
                "summaries30d", "questions30d")) {
            assertThat(body.path(field).asLong(-1)).as(field).isZero();
        }
        assertThat(body.path("quotaBytes").asLong()).isEqualTo(500L * 1024 * 1024);
        assertThat(body.path("byCategory")).isEmpty();
        assertThat(body.path("recentDocuments")).isEmpty();
    }

    @Test
    void soLieuDungVaChiCuaMinh() throws Exception {
        var a = account();
        var category = call(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Học tập\",\"color\":\"#112233\"}"), a).path("id").asLong();
        var first = upload(a, "tai-lieu-1", category);
        for (int i = 2; i <= 6; i++) {
            upload(a, "tai-lieu-" + i, i == 2 ? category : null);
        }
        var second = first + 1;
        status(first, DocumentStatus.READY);
        status(second, DocumentStatus.FAILED);
        summarize(first);
        var session = new ChatSession();
        session.setUser(users.findById(a.id()).orElseThrow());
        session.setDocument(documents.findById(first).orElseThrow());
        sessions.saveAndFlush(session);
        say(session, MessageRole.USER);
        say(session, MessageRole.ASSISTANT);
        var old = say(session, MessageRole.USER);
        jdbc.update("update chat_messages set created_at = created_at - interval 31 day where id = ?", old);
        var other = account();
        upload(other, "cua-nguoi-khac", null);

        var body = call(get("/api/dashboard"), a);

        assertThat(body.path("totalDocuments").asInt()).isEqualTo(6);
        assertThat(body.path("readyDocuments").asInt()).isEqualTo(1);
        assertThat(body.path("failedDocuments").asInt()).isEqualTo(1);
        assertThat(body.path("usedBytes").asLong()).isEqualTo(documents.tongDungLuong(a.id()));
        assertThat(body.path("summaries30d").asInt()).isEqualTo(1);
        assertThat(body.path("questions30d").asInt()).isEqualTo(1);
        assertThat(body.path("recentDocuments")).hasSize(5);
        assertThat(body.path("recentDocuments").get(0).path("title").asText()).isEqualTo("tai-lieu-6");
        var groups = body.path("byCategory");
        assertThat(groups).hasSize(2);
        assertThat(groups.get(0).path("name").asText()).isEqualTo("Học tập");
        assertThat(groups.get(0).path("categoryId").asLong()).isEqualTo(category);
        assertThat(groups.get(0).path("count").asInt()).isEqualTo(2);
        assertThat(groups.get(1).path("name").asText()).isEqualTo("Chưa phân loại");
        assertThat(groups.get(1).path("categoryId").isNull()).isTrue();
        assertThat(groups.get(1).path("count").asInt()).isEqualTo(4);
        assertThat(call(get("/api/dashboard"), other).path("totalDocuments").asInt()).isEqualTo(1);
    }
}
