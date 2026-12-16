package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.SummaryGenerator.Section;
import com.minimydocs.ai.SummaryGenerator.SummaryResult;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SummaryApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired ChunkStore store;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean SummaryGenerator generator;

    record Account(long id, String bearer) {}

    @BeforeEach
    void geminiGia() {
        when(generator.model()).thenReturn("gemini-x");
        when(generator.generate(any(), any())).thenReturn(result("Bản 1"));
    }

    private static SummaryResult result(String overview) {
        return new SummaryResult(overview, List.of(new KeyPoint("Ý", List.of(1, 2))), List.of("khóa"));
    }

    private Account account() throws Exception {
        var email = "s" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        return new Account(users.findByEmail(email).orElseThrow().getId(),
                "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText());
    }

    private long readyDocument(Account a) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", a.bearer())).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        store.replace(documents.findById(id).orElseThrow(),
                List.of(new TextChunk(1, 0, "trang một", 3), new TextChunk(2, 1, "trang hai", 3)),
                List.of(new float[] {1}, new float[] {1}), "m");
        jdbc.update("update documents set status = 'READY' where id = ?", id);
        return id;
    }

    private MockHttpServletResponse read(Account a, long id) throws Exception {
        return mvc.perform(get("/api/documents/" + id + "/summary").header("Authorization", a.bearer()))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse create(Account a, long id) throws Exception {
        return mvc.perform(post("/api/documents/" + id + "/summary").header("Authorization", a.bearer()))
                .andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void taoRoiDocLaiKhongGoiGeminiLanNua() throws Exception {
        var a = account();
        var id = readyDocument(a);
        var missing = read(a, id);
        assertThat(missing.getStatus()).isEqualTo(404);
        assertThat(body(missing).path("code").asText()).isEqualTo("SUMMARY_NOT_FOUND");
        jdbc.update("update users set ai_language = 'en' where id = ?", a.id());

        var scope = new AiUsage.Scope[1];
        when(generator.generate(any(), any())).thenAnswer(call -> {
            scope[0] = AiUsage.current();
            return result("Bản 1");
        });

        var created = create(a, id);

        assertThat(created.getStatus()).isEqualTo(200);
        assertThat(scope[0]).isEqualTo(new AiUsage.Scope(a.id(), id));
        var saved = body(read(a, id));
        assertThat(saved.path("overview").asText()).isEqualTo("Bản 1");
        assertThat(saved.path("language").asText()).isEqualTo("en");
        assertThat(saved.path("keyPoints").get(0).path("point").asText()).isEqualTo("Ý");
        assertThat(saved.path("keyPoints").get(0).path("pages").toString()).isEqualTo("[1,2]");
        assertThat(saved.path("keywords").toString()).isEqualTo("[\"khóa\"]");
        assertThat(saved.path("createdAt").asText()).isNotBlank();
        verify(generator, times(1)).generate(
                eq(List.of(new Section(1, "trang một"), new Section(2, "trang hai"))), eq("en"));
        assertThat(jdbc.queryForMap("select model, prompt_version from summaries where document_id = ?", id))
                .containsEntry("model", "gemini-x").containsEntry("prompt_version", "summary-v1");
    }

    @Test
    void taoLaiThayBanCuVaGeminiLoiThiGiuBanCu() throws Exception {
        var a = account();
        var id = readyDocument(a);
        var first = body(create(a, id)).path("createdAt").asText();
        Thread.sleep(20);
        when(generator.generate(any(), any())).thenReturn(result("Bản 2"));

        var second = body(create(a, id));

        assertThat(second.path("overview").asText()).isEqualTo("Bản 2");
        assertThat(java.time.Instant.parse(second.path("createdAt").asText()))
                .isAfter(java.time.Instant.parse(first));
        assertThat(jdbc.queryForObject("select count(*) from summaries where document_id = ?", Integer.class, id))
                .isEqualTo(1);

        when(generator.generate(any(), any())).thenThrow(new AiUnavailableException("503"));
        var failed = create(a, id);
        assertThat(failed.getStatus()).isEqualTo(503);
        assertThat(body(failed).path("code").asText()).isEqualTo("AI_UNAVAILABLE");
        assertThat(body(read(a, id)).path("overview").asText()).isEqualTo("Bản 2");
    }

    @Test
    void chuaReadyHoacCuaNguoiKhacThiKhongGoiGemini() throws Exception {
        var a = account();
        var id = readyDocument(a);
        var other = account();
        assertThat(create(other, id).getStatus()).isEqualTo(404);
        assertThat(body(read(other, id)).path("code").asText()).isEqualTo("NOT_FOUND");

        jdbc.update("update documents set status = 'PROCESSING' where id = ?", id);
        var response = create(a, id);
        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(body(response).path("code").asText()).isEqualTo("DOCUMENT_NOT_READY");
        verify(generator, never()).generate(any(), any());
    }

    @Test
    void taiLieuBiXoaTrongLucTomTatThi404() throws Exception {
        var a = account();
        var id = readyDocument(a);
        when(generator.generate(any(), any())).thenAnswer(call -> {
            jdbc.update("delete from documents where id = ?", id);
            return result("muộn");
        });

        assertThat(create(a, id).getStatus()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select count(*) from summaries where document_id = ?", Integer.class, id))
                .isZero();
    }
}
