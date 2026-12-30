package com.minimydocs.wiki;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.WikiGenerator;
import com.minimydocs.ai.WikiGenerator.Section;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Wiki cá nhân do AI viết (FR-WIKI-01..06). */
@SpringBootTest
@AutoConfigureMockMvc
class WikiApiTest extends MySqlTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean WikiGenerator generator;
    @Value("${app.storage.dir}") String storageDir;

    String a;
    long userA;

    record Reply(int status, JsonNode body, byte[] bytes, String contentType) {}

    @BeforeEach
    void chuanBi() throws Exception {
        a = account();
        userA = call(get("/api/profile"), a).body().path("id").asLong();
        when(generator.available()).thenReturn(true);
        when(generator.model()).thenReturn("gemini-x");
        when(generator.write(anyList(), anyString())).thenAnswer(call -> {
            List<Section> sections = call.getArgument(0);
            return "## Tổng quan\nNội dung " + sections.getFirst().text() + " (trang 1).";
        });
    }

    private String account() throws Exception {
        var email = "w" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        call(post("/api/auth/register"), null, Map.of("email", email, "fullName", "An", "password", "Matkhau123"));
        return "Bearer " + call(post("/api/auth/login"), null, Map.of("email", email, "password", "Matkhau123"))
                .body().path("accessToken").asText();
    }

    /** Tài liệu READY 2 trang, có chữ. */
    private long document(String bearer, String name) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", name, "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", bearer)).andReturn().getResponse();
        long id = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = 'READY', page_count = 2, processed_at = now(6) where id = ?", id);
        for (int page = 1; page <= 2; page++) {
            jdbc.update("insert into document_chunks (document_id, page_number, chunk_index, content, token_count) "
                    + "values (?, ?, ?, ?, 5)", id, page, page - 1, "chữ-" + name + "-" + page);
        }
        return id;
    }

    private Reply call(MockHttpServletRequestBuilder request, String bearer) throws Exception {
        return call(request, bearer, null);
    }

    private Reply call(MockHttpServletRequestBuilder request, String bearer, Object body) throws Exception {
        if (bearer != null) request.header("Authorization", bearer);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var response = mvc.perform(request).andReturn().getResponse();
        var bytes = response.getContentAsByteArray();
        JsonNode node = null;
        if (bytes.length > 0 && String.valueOf(response.getContentType()).contains("json")) node = json.readTree(bytes);
        return new Reply(response.getStatus(), node, bytes, response.getContentType());
    }

    private JsonNode buildAndWait(String bearer) throws Exception {
        var started = call(post("/api/wiki/build"), bearer);
        assertThat(started.status()).as(String.valueOf(started.body())).isEqualTo(202);
        return waitIdle(bearer);
    }

    private JsonNode waitIdle(String bearer) throws Exception {
        long deadline = System.currentTimeMillis() + 15_000;
        while (true) {
            var status = call(get("/api/wiki"), bearer).body();
            if (!status.path("running").asBoolean()) return status;
            assertThat(System.currentTimeMillis()).as("wiki chạy quá lâu").isLessThan(deadline);
            Thread.sleep(50);
        }
    }

    private Path wikiDir(long userId) {
        return Path.of(storageDir).toAbsolutePath().resolve(userId + "/wiki");
    }

    private static JsonNode pageOf(JsonNode status, long documentId) {
        for (var p : status.path("pages")) if (p.path("documentId").asLong() == documentId) return p;
        return null;
    }

    @Test
    void sinhMoiTaiLieuMotTrangVaMucLucGhiRaFile() throws Exception {
        long one = document(a, "Hợp đồng.pdf");
        long two = document(a, "Bảng giá.pdf");

        var status = buildAndWait(a);

        assertThat(status.path("total").asInt()).isEqualTo(2);
        assertThat(status.path("done").asInt()).isEqualTo(2);
        assertThat(status.path("failed").asInt()).isZero();
        assertThat(status.path("updatedAt").isNull()).isFalse();
        assertThat(status.path("pendingDocuments").asInt()).isZero();
        assertThat(status.path("pages").get(0).path("slug").asText()).isEqualTo(WikiMarkdown.INDEX_SLUG);
        var page = pageOf(status, one);
        assertThat(page.path("slug").asText()).isEqualTo("hop-dong-" + one);
        assertThat(page.path("status").asText()).isEqualTo("READY");
        assertThat(pageOf(status, two).path("title").asText()).isEqualTo("Bảng giá");

        var shown = call(get("/api/wiki/pages/hop-dong-" + one), a).body();
        assertThat(shown.path("content").asText()).startsWith("# Hợp đồng")
                .contains("Nội dung chữ-Hợp đồng.pdf-1", "(trang [1](/documents/" + one + "?page=1))");
        assertThat(shown.path("documentId").asLong()).isEqualTo(one);
        var index = call(get("/api/wiki/pages/" + WikiMarkdown.INDEX_SLUG), a).body().path("content").asText();
        assertThat(index).contains("(/wiki/hop-dong-" + one + ")", "(/wiki/bang-gia-" + two + ")");

        var file = Files.readString(wikiDir(userA).resolve("hop-dong-" + one + ".md"));
        assertThat(file).contains("# Hợp đồng", "(trang 1)", "](muc-luc.md)").doesNotContain("/documents/");
        assertThat(Files.readString(wikiDir(userA).resolve("muc-luc.md"))).contains("(bang-gia-" + two + ".md)");
        verify(generator, times(2)).write(anyList(), org.mockito.ArgumentMatchers.eq("vi"));
    }

    @Test
    void chiSinhLaiTaiLieuMoiHoacDaXuLyLaiVaXoaTrangCuaTaiLieuBiXoa() throws Exception {
        long one = document(a, "Một.pdf");
        long two = document(a, "Hai.pdf");
        buildAndWait(a);
        var slugTwo = "hai-" + two;
        assertThat(Files.exists(wikiDir(userA).resolve(slugTwo + ".md"))).isTrue();

        long three = document(a, "Ba.pdf");
        jdbc.update("update documents set processed_at = date_add(processed_at, interval 1 second) where id = ?", one);
        assertThat(call(get("/api/wiki"), a).body().path("pendingDocuments").asInt()).isEqualTo(2);
        call(delete("/api/documents/" + two), a);

        var status = buildAndWait(a);

        assertThat(status.path("total").asInt()).isEqualTo(2);
        verify(generator, times(4)).write(anyList(), anyString());
        assertThat(pageOf(status, two)).isNull();
        assertThat(pageOf(status, three)).isNotNull();
        assertThat(call(get("/api/wiki/pages/" + slugTwo), a).status()).isEqualTo(404);
        assertThat(Files.exists(wikiDir(userA).resolve(slugTwo + ".md"))).isFalse();
        assertThat(call(get("/api/wiki/pages/" + WikiMarkdown.INDEX_SLUG), a).body().path("content").asText())
                .doesNotContain(slugTwo);

        buildAndWait(a);
        verify(generator, times(4)).write(anyList(), anyString());
    }

    @Test
    void xoaTaiLieuXoaNgayFileWikiCuaNoVaCapNhatMucLuc() throws Exception {
        document(a, "Một.pdf");
        long two = document(a, "Hai.pdf");
        buildAndWait(a);
        var file = wikiDir(userA).resolve("hai-" + two + ".md");
        assertThat(Files.exists(file)).isTrue();

        assertThat(call(delete("/api/documents/" + two), a).status()).isEqualTo(204);

        assertThat(Files.exists(file)).isFalse();
        assertThat(Files.readString(wikiDir(userA).resolve("muc-luc.md"))).doesNotContain("hai-" + two);
        verify(generator, times(2)).write(anyList(), anyString());
    }

    @Test
    void loiAiGiuTrangCuDanhDauLoiVaLanSauSinhTiep() throws Exception {
        long one = document(a, "Một.pdf");
        buildAndWait(a);
        jdbc.update("update documents set processed_at = date_add(processed_at, interval 1 second) where id = ?", one);
        org.mockito.Mockito.doThrow(new AiUnavailableException("503")).when(generator).write(anyList(), anyString());

        var status = buildAndWait(a);

        assertThat(status.path("failed").asInt()).isEqualTo(1);
        var page = pageOf(status, one);
        assertThat(page.path("status").asText()).isEqualTo("FAILED");
        assertThat(page.path("hasContent").asBoolean()).isTrue();
        var shown = call(get("/api/wiki/pages/" + page.path("slug").asText()), a).body();
        assertThat(shown.path("content").asText()).contains("Nội dung chữ-Một.pdf-1");
        assertThat(shown.path("status").asText()).isEqualTo("FAILED");

        org.mockito.Mockito.doReturn("## Tổng quan\nBản mới.").when(generator).write(anyList(), anyString());
        var again = buildAndWait(a);
        assertThat(pageOf(again, one).path("status").asText()).isEqualTo("READY");
        assertThat(call(get("/api/wiki/pages/" + page.path("slug").asText()), a).body().path("content").asText())
                .contains("Bản mới.");
    }

    @Test
    void haiLanLoiAiLienTiepThiDungSom() throws Exception {
        document(a, "Một.pdf");
        document(a, "Hai.pdf");
        document(a, "Ba.pdf");
        org.mockito.Mockito.doThrow(new AiUnavailableException("429")).when(generator).write(anyList(), anyString());

        var status = buildAndWait(a);

        verify(generator, times(2)).write(anyList(), anyString());
        assertThat(status.path("stopped").asBoolean()).isTrue();
        assertThat(status.path("failed").asInt()).isEqualTo(2);
        assertThat(status.path("pendingDocuments").asInt()).isEqualTo(3);
    }

    @Test
    void chuaCoTaiLieuSanSangHoacThieuKeyThiTuChoi() throws Exception {
        var none = call(post("/api/wiki/build"), a);
        assertThat(none.status()).isEqualTo(409);
        assertThat(none.body().path("code").asText()).isEqualTo("WIKI_NO_DOCUMENTS");

        document(a, "Một.pdf");
        when(generator.available()).thenReturn(false);
        var noKey = call(post("/api/wiki/build"), a);
        assertThat(noKey.status()).isEqualTo(503);
        assertThat(noKey.body().path("code").asText()).isEqualTo("AI_UNAVAILABLE");
        verify(generator, never()).write(anyList(), anyString());
    }

    @Test
    void moiNguoiDungChiMotLanSinhCungLuc() throws Exception {
        document(a, "Một.pdf");
        var release = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        org.mockito.Mockito.doAnswer(call -> {
            entered.countDown();
            release.await(10, TimeUnit.SECONDS);
            return "## Tổng quan\nXong.";
        }).when(generator).write(anyList(), anyString());

        assertThat(call(post("/api/wiki/build"), a).status()).isEqualTo(202);
        assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
        var running = call(get("/api/wiki"), a).body();
        assertThat(running.path("running").asBoolean()).isTrue();
        assertThat(running.path("total").asInt()).isEqualTo(1);
        var second = call(post("/api/wiki/build"), a);
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.body().path("code").asText()).isEqualTo("WIKI_BUILD_RUNNING");

        var b = account();
        document(b, "Của B.pdf");
        assertThat(call(post("/api/wiki/build"), b).status()).isEqualTo(202);

        release.countDown();
        waitIdle(a);
        waitIdle(b);
    }

    @Test
    void wikiCuaNguoiKhacTra404() throws Exception {
        long one = document(a, "Một.pdf");
        buildAndWait(a);
        var b = account();

        assertThat(call(get("/api/wiki/pages/mot-" + one), b).status()).isEqualTo(404);
        assertThat(call(get("/api/wiki/pages/" + WikiMarkdown.INDEX_SLUG), b).status()).isEqualTo(404);
        assertThat(call(get("/api/wiki/export"), b).status()).isEqualTo(404);
        assertThat(call(get("/api/wiki"), b).body().path("pages")).isEmpty();
        assertThat(call(get("/api/wiki/pages/Mot-" + one), a).status()).isEqualTo(404);
        assertThat(call(get("/api/wiki"), null).status()).isEqualTo(401);
    }

    @Test
    void taiToanBoWikiDangZip() throws Exception {
        long one = document(a, "Một.pdf");
        buildAndWait(a);

        var zip = call(get("/api/wiki/export"), a);

        assertThat(zip.status()).isEqualTo(200);
        assertThat(zip.contentType()).isEqualTo("application/zip");
        var entries = new HashMap<String, String>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip.bytes()))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                entries.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertThat(entries).containsOnlyKeys("muc-luc.md", "mot-" + one + ".md");
        assertThat(entries.get("muc-luc.md")).contains("(mot-" + one + ".md)");
        assertThat(entries.get("mot-" + one + ".md")).contains("# Một", "(trang 1)");
    }

    @Test
    void doiNgonNguAiThiKhungTheoPhanThanConMucLucTheoCaiDat() throws Exception {
        long one = document(a, "Một.pdf");
        buildAndWait(a);
        jdbc.update("update users set ai_language = 'ja' where id = ?", userA);

        var status = call(get("/api/wiki"), a).body();
        assertThat(status.path("pages").get(0).path("title").asText()).isEqualTo("Wiki目次");
        assertThat(status.path("pendingDocuments").asInt()).isEqualTo(1);
        assertThat(call(get("/api/wiki/pages/mot-" + one), a).body().path("content").asText())
                .contains("Tài liệu gốc", "(trang [1]");

        buildAndWait(a);
        assertThat(call(get("/api/wiki/pages/mot-" + one), a).body().path("content").asText())
                .contains("元のドキュメント", "ページ)").doesNotContain("trang");
        assertThat(Files.readString(wikiDir(userA).resolve("muc-luc.md"))).startsWith("# Wiki目次");
        verify(generator).write(anyList(), org.mockito.ArgumentMatchers.eq("ja"));
    }

    private int daDung(String operation) {
        return jdbc.queryForObject("select coalesce(sum(used), 0) from ai_daily_usage where user_id = ? and operation = ?",
                Integer.class, userA, operation);
    }

    private void datDaDung(String operation, int used) {
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, ?, ?)", userA,
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")), operation, used);
    }

    @Test
    void hetLuotWikiThiKhongBatDauCapNhat() throws Exception {
        document(a, "Một.pdf");
        datDaDung("WIKI", 20);

        var reply = call(post("/api/wiki/build"), a);

        assertThat(reply.status()).isEqualTo(429);
        assertThat(reply.body().path("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(call(get("/api/wiki"), a).body().path("running").asBoolean()).isFalse();
    }

    @Test
    void hetLuotGiuaChungThiDungVaDeTaiLieuConLaiChoLanSau() throws Exception {
        document(a, "Một.pdf");
        long two = document(a, "Hai.pdf");
        datDaDung("WIKI", 19);

        var status = buildAndWait(a);

        assertThat(status.path("stopped").asBoolean()).isTrue();
        assertThat(status.path("done").asInt()).isEqualTo(1);
        assertThat(status.path("failed").asInt()).isZero();
        assertThat(status.path("pendingDocuments").asInt()).isEqualTo(1);
        assertThat(pageOf(status, two)).isNull();
        verify(generator, times(1)).write(anyList(), anyString());
    }

    @Test
    void trangWikiLoiThiHoanLuot() throws Exception {
        document(a, "Một.pdf");
        org.mockito.Mockito.doThrow(new AiUnavailableException("503")).when(generator).write(anyList(), anyString());

        assertThat(buildAndWait(a).path("failed").asInt()).isEqualTo(1);

        assertThat(daDung("WIKI")).isZero();
    }

    @Test
    void hetLuotNhungKhongConGiDeSinhThiVanCapNhatMucLuc() throws Exception {
        document(a, "Một.pdf");
        buildAndWait(a);
        jdbc.update("update ai_daily_usage set used = 20 where user_id = ?", userA);

        assertThat(buildAndWait(a).path("stopped").asBoolean()).isFalse();
    }

    @Test
    void dangChayMaHetLuotThiVanBaoDangChay() throws Exception {
        document(a, "Một.pdf");
        datDaDung("WIKI", 19);
        var release = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        org.mockito.Mockito.doAnswer(call -> {
            entered.countDown();
            release.await(10, TimeUnit.SECONDS);
            return "## Tổng quan";
        }).when(generator).write(anyList(), anyString());
        try {
            assertThat(call(post("/api/wiki/build"), a).status()).isEqualTo(202);
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();

            var again = call(post("/api/wiki/build"), a);

            assertThat(again.status()).isEqualTo(409);
            assertThat(again.body().path("code").asText()).isEqualTo("WIKI_BUILD_RUNNING");
        } finally {
            release.countDown();
        }
        waitIdle(a);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void loiLucCapNhatThiLogKhongKemThongBaoCuaNgoaiLe(CapturedOutput output) throws Exception {
        document(a, "Một.pdf");
        when(generator.model()).thenThrow(new IllegalStateException("noi-dung-rieng-tu"));

        buildAndWait(a);

        assertThat(output).contains("Cập nhật wiki của người dùng " + userA + " lỗi")
                .contains("WikiService.run").doesNotContain("noi-dung-rieng-tu");
    }
}
