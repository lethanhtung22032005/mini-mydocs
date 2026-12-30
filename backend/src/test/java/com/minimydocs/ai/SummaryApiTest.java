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
        when(generator.generate(any(), any(), any(), any())).thenReturn(result("Bản 1"));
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
        when(generator.generate(any(), any(), any(), any())).thenAnswer(call -> {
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
                eq(List.of(new Section(1, "trang một"), new Section(2, "trang hai"))), eq("en"), eq(SummaryStyle.KEY_POINTS), eq(List.of()));
        assertThat(jdbc.queryForMap("select model, prompt_version from summaries where document_id = ?", id))
                .containsEntry("model", "gemini-x").containsEntry("prompt_version", "summary-v2");
    }

    @Test
    void taoLaiThayBanCuVaGeminiLoiThiGiuBanCu() throws Exception {
        var a = account();
        var id = readyDocument(a);
        var first = body(create(a, id)).path("createdAt").asText();
        Thread.sleep(20);
        when(generator.generate(any(), any(), any(), any())).thenReturn(result("Bản 2"));

        var second = body(create(a, id));

        assertThat(second.path("overview").asText()).isEqualTo("Bản 2");
        assertThat(java.time.Instant.parse(second.path("createdAt").asText()))
                .isAfter(java.time.Instant.parse(first));
        assertThat(jdbc.queryForObject("select count(*) from summaries where document_id = ?", Integer.class, id))
                .isEqualTo(1);

        when(generator.generate(any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));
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
        verify(generator, never()).generate(any(), any(), any(), any());
    }

    @Test
    void taiLieuBiXoaTrongLucTomTatThi404() throws Exception {
        var a = account();
        var id = readyDocument(a);
        when(generator.generate(any(), any(), any(), any())).thenAnswer(call -> {
            jdbc.update("delete from documents where id = ?", id);
            return result("muộn");
        });

        assertThat(create(a, id).getStatus()).isEqualTo(404);
        assertThat(jdbc.queryForObject("select count(*) from summaries where document_id = ?", Integer.class, id))
                .isZero();
    }

    private MockHttpServletResponse create(Account a, long id, String body) throws Exception {
        return mvc.perform(post("/api/documents/" + id + "/summary").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }

    private JsonNode read(Account a, long id, String query) throws Exception {
        return body(mvc.perform(get("/api/documents/" + id + "/summary" + query).header("Authorization", a.bearer()))
                .andReturn().getResponse());
    }

    private void soTrang(long id, int pages) {
        jdbc.update("update documents set page_count = ? where id = ?", pages, id);
    }

    @Test
    void moiKieuVaKhoangTrangLuuMotBanRieng() throws Exception {
        var a = account();
        var id = readyDocument(a);
        soTrang(id, 2);
        when(generator.generate(any(), any(), eq(SummaryStyle.BRIEF), any())).thenReturn(result("Ngắn"));
        when(generator.generate(any(), any(), eq(SummaryStyle.QUIZ), any())).thenReturn(result("Câu hỏi"));

        create(a, id);
        assertThat(create(a, id, "{\"style\":\"BRIEF\"}").getStatus()).isEqualTo(200);
        var ranged = create(a, id, "{\"style\":\"QUIZ\",\"pageFrom\":2,\"pageTo\":2}");

        assertThat(body(ranged).path("style").asText()).isEqualTo("QUIZ");
        assertThat(body(ranged).path("pageFrom").asInt()).isEqualTo(2);
        verify(generator).generate(eq(List.of(new Section(2, "trang hai"))), eq("vi"), eq(SummaryStyle.QUIZ), any());
        assertThat(read(a, id, "").path("overview").asText()).isEqualTo("Bản 1");
        assertThat(read(a, id, "?style=BRIEF").path("overview").asText()).isEqualTo("Ngắn");
        assertThat(read(a, id, "?style=QUIZ&from=2&to=2").path("overview").asText()).isEqualTo("Câu hỏi");
        assertThat(read(a, id, "?style=QUIZ").path("code").asText()).isEqualTo("SUMMARY_NOT_FOUND");

        create(a, id, "{\"style\":\"BRIEF\"}"); // tạo lại chỉ thay đúng bản đó
        var list = body(mvc.perform(get("/api/documents/" + id + "/summaries").header("Authorization", a.bearer()))
                .andReturn().getResponse());
        assertThat(list).hasSize(3);
        assertThat(list.get(0).path("style").asText()).isEqualTo("BRIEF");
        assertThat(list.get(0).path("createdAt").asText()).isNotBlank();
    }

    @Test
    void kieuHoacKhoangTrangSaiThiKhongGoiGemini() throws Exception {
        var a = account();
        var id = readyDocument(a);
        soTrang(id, 5); // trang 3–5 không có chữ

        for (var bad : new String[] {"{\"style\":\"LA\"}", "{\"pageFrom\":1}", "{\"pageTo\":1}",
                "{\"pageFrom\":0,\"pageTo\":1}", "{\"pageFrom\":2,\"pageTo\":1}",
                "{\"pageFrom\":1,\"pageTo\":6}", "{\"pageFrom\":4,\"pageTo\":5}"}) {
            assertThat(create(a, id, bad).getStatus()).as(bad).isEqualTo(400);
        }
        assertThat(mvc.perform(get("/api/documents/" + id + "/summary?style=LA").header("Authorization", a.bearer()))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
        verify(generator, never()).generate(any(), any(), any(), any());
    }

    @Test
    void nguoiKhacKhongXemDuocDanhSachBanTomTat() throws Exception {
        var a = account();
        var id = readyDocument(a);
        create(a, id);

        assertThat(mvc.perform(get("/api/documents/" + id + "/summaries")
                .header("Authorization", account().bearer())).andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    private int daDung(Account a, String operation) {
        return jdbc.queryForObject("select coalesce(sum(used), 0) from ai_daily_usage where user_id = ? and operation = ?",
                Integer.class, a.id(), operation);
    }

    @Test
    void hetLuotTomTatThi429KhongGoiGeminiVanDocDuocBanCu() throws Exception {
        var a = account();
        var id = readyDocument(a);
        create(a, id);
        jdbc.update("update ai_daily_usage set used = 20 where user_id = ?", a.id());

        var response = create(a, id);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(body(response).path("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(body(response).path("details").path("limit").asInt()).isEqualTo(20);
        assertThat(read(a, id).getStatus()).isEqualTo(200);
        verify(generator, times(1)).generate(any(), any(), any(), any());
    }

    @Test
    void truMotLuotMoiLanTaoGeminiLoiThiHoanLai() throws Exception {
        var a = account();
        var id = readyDocument(a);
        create(a, id);
        assertThat(daDung(a, "SUMMARY")).isEqualTo(1);

        when(generator.generate(any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));
        assertThat(create(a, id).getStatus()).isEqualTo(503);
        assertThat(daDung(a, "SUMMARY")).isEqualTo(1);
    }
}
