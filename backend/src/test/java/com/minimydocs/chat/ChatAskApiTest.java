package com.minimydocs.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AnswerGenerator;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ChatAskApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RetrievalService retrieval;
    @MockitoBean AnswerGenerator generator;

    record Account(long id, String bearer) {}

    Account a;
    long documentId;
    long sessionId;

    @BeforeEach
    void chuanBi() throws Exception {
        a = account();
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "Hợp đồng.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", a.bearer())).andReturn().getResponse();
        documentId = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = 'READY' where id = ?", documentId);
        var open = mvc.perform(get("/api/documents/" + documentId + "/chat").header("Authorization", a.bearer()))
                .andReturn().getResponse();
        sessionId = json.readTree(open.getContentAsByteArray()).path("sessionId").asLong();
        when(retrieval.retrieve(a.id(), documentId, "Bao lâu?")).thenReturn(List.of(
                new Match(1L, documentId, 2, "Thời hạn 12 tháng", 0.9),
                new Match(2L, documentId, 5, "😀".repeat(400), 0.7)));
    }

    private Account account() throws Exception {
        var email = "q" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        return new Account(users.findByEmail(email).orElseThrow().getId(),
                "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText());
    }

    private MockHttpServletResponse ask(Account who, String question) throws Exception {
        return mvc.perform(post("/api/chat/sessions/" + sessionId + "/messages")
                .header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("question", question)))).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void geminiTra(String text, boolean notFound, Integer... sources) {
        when(generator.answer(any(), any(), any(), any()))
                .thenReturn(new AnswerGenerator.Answer(text, List.of(sources), notFound));
    }

    private int messageCount() {
        return jdbc.queryForObject("select count(*) from chat_messages where session_id = ?", Integer.class, sessionId);
    }

    @Test
    void traLoiKemNguonVaLuuLichSu() throws Exception {
        geminiTra("12 tháng [1], xem thêm [2] và [7].", false, 1, 2, 7, 1, 0);

        var response = ask(a, "  Bao lâu?  ");

        assertThat(response.getStatus()).isEqualTo(200);
        var message = body(response);
        assertThat(message.path("role").asText()).isEqualTo("ASSISTANT");
        assertThat(message.path("answer").asText()).isEqualTo("12 tháng [1], xem thêm [2] và.");
        assertThat(message.path("notFound").asBoolean()).isFalse();
        var citations = message.path("citations");
        assertThat(citations).hasSize(2);
        assertThat(citations.get(0).path("sourceNo").asInt()).isEqualTo(1);
        assertThat(citations.get(0).path("page").asInt()).isEqualTo(2);
        assertThat(citations.get(0).path("documentTitle").asText()).isEqualTo("Hợp đồng");
        assertThat(citations.get(0).path("excerpt").asText()).isEqualTo("Thời hạn 12 tháng");
        assertThat(citations.get(0).path("score").asDouble()).isEqualTo(0.9);
        var excerpt = citations.get(1).path("excerpt").asText();
        assertThat(excerpt.codePointCount(0, excerpt.length())).isEqualTo(300);

        var history = body(mvc.perform(get("/api/documents/" + documentId + "/chat")
                .header("Authorization", a.bearer())).andReturn().getResponse()).path("messages");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).path("answer").asText()).isEqualTo("Bao lâu?");
        var saved = (com.fasterxml.jackson.databind.node.ObjectNode) history.get(1);
        saved.remove("createdAt"); // CSDL chỉ giữ đến micro giây
        ((com.fasterxml.jackson.databind.node.ObjectNode) message).remove("createdAt");
        assertThat(saved).isEqualTo(message);
    }

    @Test
    void nguonGhiGopTrongMotNgoacDuocTachVaLoc() throws Exception {
        geminiTra("Mười hai tháng [1, 2].", false);
        var grouped = body(ask(a, "Bao lâu?"));
        assertThat(grouped.path("answer").asText()).isEqualTo("Mười hai tháng [1][2].");
        assertThat(grouped.path("citations")).hasSize(2);

        geminiTra("Một [1-2] hai [1; 7] ba [7, 9].", false, 1);
        var mixed = body(ask(a, "Bao lâu?"));
        assertThat(mixed.path("answer").asText()).isEqualTo("Một [1][2] hai [1] ba.");
        assertThat(mixed.path("citations")).hasSize(2);
    }

    @Test
    void khongCoDoanDatNguongThiKhongGoiGemini() throws Exception {
        jdbc.update("update users set ai_language = 'en' where id = ?", a.id());
        when(retrieval.retrieve(anyLong(), anyLong(), any())).thenReturn(List.of());

        var message = body(ask(a, "Bao lâu?"));

        assertThat(message.path("notFound").asBoolean()).isTrue();
        assertThat(message.path("answer").asText()).isEqualTo("This information was not found in the document.");
        assertThat(message.path("citations")).isEmpty();
        assertThat(messageCount()).isEqualTo(2);
        verify(generator, never()).answer(any(), any(), any(), any());
    }

    @Test
    void geminiBaoKhongThayHoacKhongCoNguonHopLeThiTraCauCoDinh() throws Exception {
        var fixed = "Không tìm thấy thông tin này trong tài liệu.";
        geminiTra("bịa [1]", true, 1);
        assertThat(body(ask(a, "Bao lâu?")).path("answer").asText()).isEqualTo(fixed);

        geminiTra("không nguồn", false, 9);
        var message = body(ask(a, "Bao lâu?"));
        assertThat(message.path("answer").asText()).isEqualTo(fixed);
        assertThat(message.path("notFound").asBoolean()).isTrue();
        assertThat(message.path("citations")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void guiSauTinNhanGanNhat() throws Exception {
        geminiTra("ok [1]", false, 1);
        for (int i = 0; i < 5; i++) ask(a, "Bao lâu?");

        ArgumentCaptor<List<AnswerGenerator.Turn>> history = ArgumentCaptor.forClass(List.class);
        verify(generator, org.mockito.Mockito.times(5)).answer(any(), any(), history.capture(), any());

        assertThat(history.getValue()).hasSize(6).first()
                .isEqualTo(new AnswerGenerator.Turn(true, "Bao lâu?"));
        assertThat(history.getValue().getLast()).isEqualTo(new AnswerGenerator.Turn(false, "ok [1]"));
    }

    @Test
    void geminiLoiThi503VaKhongLuuGi() throws Exception {
        when(generator.answer(any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));

        var response = ask(a, "Bao lâu?");

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(body(response).path("code").asText()).isEqualTo("AI_UNAVAILABLE");
        assertThat(messageCount()).isZero();
    }

    @Test
    void cauHoiSaiChuaReadyNguoiKhacVaTaiLieuBiXoa() throws Exception {
        assertThat(ask(a, "   ").getStatus()).isEqualTo(400);
        assertThat(ask(a, "x".repeat(1001)).getStatus()).isEqualTo(400);
        assertThat(ask(account(), "Bao lâu?").getStatus()).isEqualTo(404);
        verify(retrieval, never()).retrieve(anyLong(), anyLong(), any());

        jdbc.update("update documents set status = 'PROCESSING' where id = ?", documentId);
        assertThat(body(ask(a, "Bao lâu?")).path("code").asText()).isEqualTo("DOCUMENT_NOT_READY");

        jdbc.update("update documents set status = 'READY' where id = ?", documentId);
        when(generator.answer(any(), any(), any(), any())).thenAnswer(call -> {
            jdbc.update("delete from documents where id = ?", documentId);
            return new AnswerGenerator.Answer("muộn [1]", List.of(1), false);
        });
        assertThat(ask(a, "Bao lâu?").getStatus()).isEqualTo(404);
        assertThat(messageCount()).isZero();
    }
}
