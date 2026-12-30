package com.minimydocs.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.KeyPoint;
import com.minimydocs.ai.SummaryGenerator;
import com.minimydocs.ai.SummaryGenerator.SummaryResult;
import com.minimydocs.ai.SummaryStyle;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.processing.ChunkStore;
import com.minimydocs.processing.TextChunk;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class StudyApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired ChunkStore store;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean SummaryGenerator generator;

    record Account(long id, String bearer) {}

    record Reply(int status, JsonNode body) {
        String code() {
            return body.path("code").asText();
        }
    }

    @BeforeEach
    void geminiGia() {
        when(generator.model()).thenReturn("gemini-x");
        when(generator.generate(any(), any(), any(), any())).thenReturn(quiz("Câu 1", "Câu 2"));
    }

    private static SummaryResult quiz(String... questions) {
        return new SummaryResult("Ôn", java.util.Arrays.stream(questions)
                .map(q -> new KeyPoint(q, List.of(2, 3), "Đáp án của " + q)).toList(), List.of());
    }

    private Account account() throws Exception {
        var email = "on" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        var body = json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
        return new Account(users.findByEmail(email).orElseThrow().getId(),
                "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText());
    }

    private long document(Account a) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", a.bearer())).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        store.replace(documents.findById(id).orElseThrow(), List.of(new TextChunk(1, 0, "một", 3)),
                List.of(new float[] {1}), "m");
        jdbc.update("update documents set status = 'READY', page_count = 3 where id = ?", id);
        return id;
    }

    private Reply call(Account a, HttpMethod method, String path, Object body) throws Exception {
        var builder = request(method, "/api" + path).header("Authorization", a.bearer());
        if (body != null) builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var response = mvc.perform(builder).andReturn().getResponse();
        return new Reply(response.getStatus(), json.readTree(response.getContentAsByteArray()));
    }

    private Reply get(Account a, String path) throws Exception {
        return call(a, HttpMethod.GET, path, null);
    }

    private Reply send(Account a, String path, Object body) throws Exception {
        return call(a, HttpMethod.POST, path, body);
    }

    private long card(Account a, long document, String question) throws Exception {
        var reply = send(a, "/documents/" + document + "/cards", Map.of("question", question, "answer", "Đ", "page", 1));
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().path("id").asLong();
    }

    private int summaryTurns(Account a) {
        return jdbc.queryForObject("select coalesce(sum(used), 0) from ai_daily_usage where user_id = ? "
                + "and operation = 'SUMMARY'", Integer.class, a.id());
    }

    @Test
    void geminiDatCauHoiMoiKhongHoiLaiCauDaCo() throws Exception {
        var a = account();
        var id = document(a);

        var first = send(a, "/documents/" + id + "/cards/generate", null);
        assertThat(first.body()).isEqualTo(json.readTree("{\"added\":2,\"skipped\":0}"));

        when(generator.generate(any(), any(), any(), any())).thenReturn(quiz("câu  2", "Câu 3"));
        var second = send(a, "/documents/" + id + "/cards/generate", Map.of("pageFrom", 1, "pageTo", 1));
        assertThat(second.body()).isEqualTo(json.readTree("{\"added\":1,\"skipped\":1}"));
        verify(generator).generate(any(), eq("vi"), eq(SummaryStyle.QUIZ), eq(List.of("Câu 2", "Câu 1")));

        var cards = get(a, "/documents/" + id + "/cards").body();
        assertThat(cards.findValuesAsText("question")).containsExactly("Câu 3", "Câu 2", "Câu 1");
        assertThat(cards.get(0).path("page").asInt()).isEqualTo(2);
        assertThat(cards.get(0).path("next")).isEqualTo(json.readTree("{\"AGAIN\":0,\"HARD\":1,\"GOOD\":2,\"EASY\":4}"));
        assertThat(summaryTurns(a)).isEqualTo(2);
        // không đụng tới bản tóm tắt đã lưu
        assertThat(get(a, "/documents/" + id + "/summaries").body()).isEmpty();
    }

    @Test
    void lamTheTuBanCauHoiDaLuuKhongGoiGemini() throws Exception {
        var a = account();
        var id = document(a);
        assertThat(send(a, "/documents/" + id + "/cards/from-quiz", null).code()).isEqualTo("SUMMARY_NOT_FOUND");
        send(a, "/documents/" + id + "/summary", Map.of("style", "QUIZ"));

        assertThat(send(a, "/documents/" + id + "/cards/from-quiz", null).body().path("added").asInt()).isEqualTo(2);
        assertThat(send(a, "/documents/" + id + "/cards/from-quiz", null).body().path("skipped").asInt()).isEqualTo(2);
        assertThat(summaryTurns(a)).isEqualTo(1);
    }

    @Test
    void onTheTheoLich() throws Exception {
        var a = account();
        var id = document(a);
        var one = card(a, id, "Một");
        var two = card(a, id, "Hai");
        assertThat(get(a, "/study/queue").body().findValuesAsText("question")).containsExactly("Một", "Hai");

        var good = send(a, "/cards/" + one + "/review", Map.of("grade", "GOOD", "reviews", 0));
        assertThat(good.status()).isEqualTo(200);
        assertThat(good.body().path("reviews").asInt()).isEqualTo(1);
        // bấm đúp: không chấm chồng
        var again = send(a, "/cards/" + one + "/review", Map.of("grade", "EASY", "reviews", 0));
        assertThat(again.body()).isEqualTo(good.body());
        // quên thì vẫn còn trong hôm nay
        send(a, "/cards/" + two + "/review", Map.of("grade", "AGAIN", "reviews", 0));

        assertThat(get(a, "/study/queue?documentId=" + id).body().findValuesAsText("question")).containsExactly("Hai");
        var overview = get(a, "/study").body();
        assertThat(overview.path("due").asInt()).isEqualTo(1);
        assertThat(overview.path("reviewedToday").asInt()).isEqualTo(2);
        assertThat(overview.path("streak").asInt()).isEqualTo(1);
        assertThat(overview.path("upcoming").findValuesAsText("count")).containsExactly("1", "0", "1", "0", "0", "0", "0");
        assertThat(overview.path("decks")).hasSize(1);
        assertThat(overview.path("decks").get(0).path("total").asInt()).isEqualTo(2);
        assertThat(overview.path("decks").get(0).path("due").asInt()).isEqualTo(1);

        // quá hạn thì tính vào hôm nay và được hỏi trước
        jdbc.update("update flashcards set due_on = due_on - interval 10 day where id = ?", one);
        assertThat(get(a, "/study").body().path("upcoming").get(0).path("count").asInt()).isEqualTo(2);
        assertThat(get(a, "/study/queue").body().findValuesAsText("question")).containsExactly("Một", "Hai");
    }

    @Test
    void chamSongSongChiTinhMotLan() throws Exception {
        var a = account();
        var one = card(a, document(a), "Một");
        var jobs = new ArrayList<CompletableFuture<Reply>>();
        for (int i = 0; i < 6; i++) {
            jobs.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return send(a, "/cards/" + one + "/review", Map.of("grade", "GOOD", "reviews", 0));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }));
        }
        for (var job : jobs) assertThat(job.get().body().path("reviews").asInt()).isEqualTo(1);
        assertThat(get(a, "/study").body().path("reviewedToday").asInt()).isEqualTo(1);
    }

    @Test
    void suaXoaGiuLichVaKiemTraDuLieu() throws Exception {
        var a = account();
        var id = document(a);
        var one = card(a, id, "Một");
        send(a, "/cards/" + one + "/review", Map.of("grade", "GOOD", "reviews", 0));

        var edited = call(a, HttpMethod.PUT, "/cards/" + one, Map.of("question", " Mới ", "answer", "Đáp"));
        assertThat(edited.body().path("question").asText()).isEqualTo("Mới");
        assertThat(edited.body().path("page").isNull()).isTrue();
        assertThat(edited.body().path("reviews").asInt()).isEqualTo(1);

        var path = "/documents/" + id + "/cards";
        assertThat(send(a, path, Map.of("question", "\u200B ", "answer", "x")).code()).isEqualTo("VALIDATION_ERROR");
        assertThat(send(a, path, Map.of("question", "x".repeat(501), "answer", "x")).status()).isEqualTo(400);
        assertThat(send(a, path, Map.of("question", "x", "answer", "x", "page", 4)).body().path("details").path("page")
                .asText()).isEqualTo("Số trang phải nằm trong 1–3");
        assertThat(send(a, path, Map.of("question", "x", "answer", "x", "page", 0)).status()).isEqualTo(400);
        assertThat(send(a, "/cards/" + one + "/review", Map.of("grade", "LA", "reviews", 1)).status()).isEqualTo(400);
        assertThat(send(a, "/cards/" + one + "/review", Map.of("grade", "GOOD")).status()).isEqualTo(400);

        assertThat(call(a, HttpMethod.DELETE, "/cards/" + one, null).status()).isEqualTo(204);
        assertThat(get(a, path).body()).isEmpty();
        // chuỗi ngày học không mất theo thẻ
        assertThat(get(a, "/study").body().path("streak").asInt()).isEqualTo(1);
    }

    @Test
    void dayTheThiBaoTruocKhiTonLuotAi() throws Exception {
        var a = account();
        var id = document(a);
        for (int i = 0; i < 299; i++) {
            jdbc.update("insert into flashcards (user_id, document_id, question, answer, due_on) "
                    + "values (?, ?, ?, 'x', current_date)", a.id(), id, "q" + i);
        }
        assertThat(send(a, "/documents/" + id + "/cards/generate", null).body())
                .isEqualTo(json.readTree("{\"added\":1,\"skipped\":1}"));
        assertThat(send(a, "/documents/" + id + "/cards/generate", null).code()).isEqualTo("CARD_LIMIT_REACHED");
        // bản câu hỏi đã lưu cũng không vào được: phải nói là đầy, không nói là trùng
        jdbc.update("insert into summaries (document_id, language, overview, key_points, keywords, model, prompt_version,"
                + " style) values (?, 'vi', 'x', '[]', '[]', 'm', 'v', 'QUIZ')", id);
        assertThat(send(a, "/documents/" + id + "/cards/from-quiz", null).code()).isEqualTo("CARD_LIMIT_REACHED");
        assertThat(send(a, "/documents/" + id + "/cards", Map.of("question", "x", "answer", "x")).code())
                .isEqualTo("CARD_LIMIT_REACHED");
        assertThat(summaryTurns(a)).isEqualTo(1);
    }

    @Test
    void cauDaCoGuiKemBiChanTongDoDai() {
        var long500 = java.util.stream.IntStream.range(0, 100).mapToObj(i -> {
            var card = new Flashcard();
            card.setQuestion("q".repeat(500));
            return card;
        }).toList();
        assertThat(StudyService.avoided(long500)).hasSize(16);
    }

    @Test
    void cauQuaDaiThiCatVuaCot() throws Exception {
        var a = account();
        var id = document(a);
        when(generator.generate(any(), any(), any(), any())).thenReturn(new SummaryResult("Ôn", List.of(
                new KeyPoint("a" + "😀".repeat(400), List.of(), "😀".repeat(1500))), List.of()));
        assertThat(send(a, "/documents/" + id + "/cards/generate", null).body().path("added").asInt()).isEqualTo(1);
        var card = get(a, "/documents/" + id + "/cards").body().get(0);
        assertThat(card.path("question").asText()).hasSizeLessThanOrEqualTo(500).endsWith("😀…");
        assertThat(card.path("page").isNull()).isTrue();
    }

    @Test
    void nguoiKhacNhan404VaXoaTaiLieuMatThe() throws Exception {
        var a = account();
        var b = account();
        var id = document(a);
        var one = card(a, id, "Một");
        var valid = Map.of("question", "x", "answer", "x");

        assertThat(get(b, "/documents/" + id + "/cards").status()).isEqualTo(404);
        assertThat(get(b, "/study/queue?documentId=" + id).status()).isEqualTo(404);
        assertThat(send(b, "/documents/" + id + "/cards", valid).status()).isEqualTo(404);
        assertThat(send(b, "/documents/" + id + "/cards/generate", null).status()).isEqualTo(404);
        assertThat(send(b, "/documents/" + id + "/cards/from-quiz", null).status()).isEqualTo(404);
        assertThat(call(b, HttpMethod.PUT, "/cards/" + one, valid).status()).isEqualTo(404);
        assertThat(call(b, HttpMethod.DELETE, "/cards/" + one, null).status()).isEqualTo(404);
        assertThat(send(b, "/cards/" + one + "/review", Map.of("grade", "GOOD", "reviews", 0)).status()).isEqualTo(404);
        assertThat(get(b, "/study").body().path("decks")).isEmpty();
        assertThat(get(b, "/study/queue").body()).isEmpty();
        verify(generator, never()).generate(any(), any(), any(), any());

        assertThat(call(a, HttpMethod.DELETE, "/documents/" + id, null).status()).isEqualTo(204);
        assertThat(get(a, "/study").body().path("due").asInt()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from flashcards where id = ?", Integer.class, one)).isZero();
    }
}
