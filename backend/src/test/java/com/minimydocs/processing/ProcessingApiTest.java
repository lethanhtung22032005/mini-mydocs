package com.minimydocs.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"app.processing.auto-start=true", "app.ai.api-key=khoa-gia"})
@AutoConfigureMockMvc
class ProcessingApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired DocumentProcessor processor;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @MockitoBean EmbeddingModel embeddingModel;

    @BeforeEach
    void geminiGia() {
        doAnswer(call -> ((List<?>) call.getArgument(0)).stream().map(t -> new float[] {0.5f, -1f}).toList())
                .when(embeddingModel).embed(anyList());
    }

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "p" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private static byte[] pdf(String... pageTexts) throws Exception {
        try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
            for (var text : pageTexts) {
                var page = new PDPage();
                document.addPage(page);
                try (var content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                    content.newLineAtOffset(20, 700);
                    for (var textLine : text.split("\n", -1)) {
                        content.showText(textLine);
                        content.newLineAtOffset(0, -12);
                    }
                    content.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private static String line(int page) {
        return "Page " + page + " talks about relational databases, indexes and transactions.";
    }

    private long upload(Account a, byte[] bytes) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "a.pdf", "application/pdf", bytes))
                .param("allowDuplicate", "true")
                .header("Authorization", a.bearer())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select status, error_code, error_message, page_count, processed_at, "
                + "reprocess_count from documents where id = ?", id);
    }

    private void awaitStatus(long id, DocumentStatus expected) throws InterruptedException {
        for (int i = 0; i < 200 && !expected.name().equals(row(id).get("status")); i++) Thread.sleep(50);
        assertThat(row(id).get("status")).isEqualTo(expected.name());
    }

    private int chunkCount(long id) {
        return jdbc.queryForObject("select count(*) from document_chunks where document_id = ?", Integer.class, id);
    }

    private MockHttpServletResponse reprocess(Account a, long id) throws Exception {
        return mvc.perform(post("/api/documents/" + id + "/reprocess").header("Authorization", a.bearer()))
                .andReturn().getResponse();
    }

    private String code(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray()).path("code").asText();
    }

    @Test
    void uploadXongTuXuLyThanhReadyVoiChunkDungTrang() throws Exception {
        var id = upload(account(), pdf(line(1), line(2)));

        awaitStatus(id, DocumentStatus.READY);
        assertThat(row(id)).containsEntry("page_count", 2).containsEntry("error_code", null);
        assertThat(row(id).get("processed_at")).isNotNull();
        assertThat(jdbc.queryForList("select page_number from document_chunks where document_id = ? "
                + "order by chunk_index", Integer.class, id)).containsExactly(1, 2);
    }

    @Test
    void fileHongThanhFailedCoMaVaThongBaoKhongConChunk() throws Exception {
        var id = upload(account(), "%PDF-1.4 rac".getBytes());

        awaitStatus(id, DocumentStatus.FAILED);
        assertThat(row(id)).containsEntry("error_code", "CORRUPTED");
        assertThat((String) row(id).get("error_message")).contains("hỏng");
        assertThat(chunkCount(id)).isZero();
    }

    @Test
    void xuLyLaiTaiLieuReadyKhongTaoChunkTrung() throws Exception {
        var a = account();
        var id = upload(a, pdf(line(1), line(2)));
        awaitStatus(id, DocumentStatus.READY);

        var response = reprocess(a, id);

        assertThat(response.getStatus()).isEqualTo(202);
        assertThat(json.readTree(response.getContentAsByteArray()).path("status").asText()).isEqualTo("PROCESSING");
        awaitStatus(id, DocumentStatus.READY);
        assertThat(chunkCount(id)).isEqualTo(2);
    }

    @Test
    void xuLyLaiToiDaBaLanMoiGio() throws Exception {
        var a = account();
        var id = upload(a, "%PDF-1.4 rac".getBytes());
        for (int i = 0; i < 3; i++) {
            awaitStatus(id, DocumentStatus.FAILED);
            assertThat(reprocess(a, id).getStatus()).isEqualTo(202);
        }
        awaitStatus(id, DocumentStatus.FAILED);

        var tuChoi = reprocess(a, id);
        assertThat(tuChoi.getStatus()).isEqualTo(429);
        assertThat(code(tuChoi)).isEqualTo("REPROCESS_LIMIT");

        // qua một giờ thì đếm lại
        jdbc.update("update documents set reprocess_window_start = date_sub(reprocess_window_start, "
                + "interval 61 minute) where id = ?", id);
        assertThat(reprocess(a, id).getStatus()).isEqualTo(202);
        awaitStatus(id, DocumentStatus.FAILED);
        assertThat(row(id)).containsEntry("reprocess_count", 1);
    }

    @Test
    void chiXuLyLaiDuocKhiReadyHoacFailedVaChiCuaMinh() throws Exception {
        var a = account();
        var id = upload(a, pdf(line(1)));
        awaitStatus(id, DocumentStatus.READY);

        assertThat(reprocess(account(), id).getStatus()).isEqualTo(404);
        for (var status : new String[] {"UPLOADED", "PROCESSING"}) {
            jdbc.update("update documents set status = ? where id = ?", status, id);
            var response = reprocess(a, id);
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(code(response)).isEqualTo("INVALID_STATUS_TRANSITION");
        }
    }

    @Test
    void taiLieuDaXoaThiTacVuNenDungAnToan() throws Exception {
        var a = account();
        var id = upload(a, pdf(line(1)));
        awaitStatus(id, DocumentStatus.READY);
        jdbc.update("delete from documents where id = ?", id);

        processor.processNew(id);
        processor.processClaimed(id);

        assertThat(chunkCount(id)).isZero();
    }

    @Test
    void trangThaiKhongBiGhiDeKhiSuaTaiLieuCungLuc() throws Exception {
        var id = upload(account(), pdf(line(1)));
        awaitStatus(id, DocumentStatus.READY);

        transaction.executeWithoutResult(tx -> {
            var cu = documents.findById(id).orElseThrow(); // đọc trước khi trạng thái đổi
            var khac = new TransactionTemplate(transaction.getTransactionManager());
            khac.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            khac.executeWithoutResult(t -> jdbc.update("update documents set status = 'PROCESSING' where id = ?", id));
            cu.setTitle("Tên mới");
        });

        assertThat(row(id)).containsEntry("status", "PROCESSING");
    }

    @Test
    void ketProcessingQua15PhutThiChuyenInterrupted() throws Exception {
        var a = account();
        var cu = upload(a, pdf(line(1)));
        var moi = upload(a, pdf(line(2)));
        awaitStatus(cu, DocumentStatus.READY);
        awaitStatus(moi, DocumentStatus.READY);
        jdbc.update("update documents set status = 'PROCESSING', processing_started_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)), cu);
        jdbc.update("update documents set status = 'PROCESSING', processing_started_at = utc_timestamp(6) "
                + "where id = ?", moi);

        processor.failStale();

        assertThat(row(cu)).containsEntry("status", "FAILED").containsEntry("error_code", "INTERRUPTED");
        assertThat(row(moi)).containsEntry("status", "PROCESSING");
    }

    @Test
    void khoiDongLaiThiChayTiepTaiLieuConUploaded() throws Exception {
        var id = upload(account(), pdf(line(1)));
        awaitStatus(id, DocumentStatus.READY);
        jdbc.update("update documents set status = 'UPLOADED' where id = ?", id);

        processor.onStartup();

        awaitStatus(id, DocumentStatus.READY);
    }

    @Test
    void nhieuTaiLieuXuLySongSongKhongDeadlock() throws Exception {
        var a = account();
        var bytes = pdf(java.util.stream.IntStream.rangeClosed(1, 20).mapToObj(ProcessingApiTest::line)
                .toArray(String[]::new));
        var ids = new java.util.ArrayList<Long>();
        for (int i = 0; i < 16; i++) ids.add(upload(a, bytes));

        for (var id : ids) {
            for (int i = 0; i < 400 && !java.util.Set.of("READY", "FAILED").contains(row(id).get("status")); i++) {
                Thread.sleep(50);
            }
        }
        assertThat(ids).extracting(id -> row(id).get("status")).containsOnly("READY");
    }

    /** Tác vụ nền chạy cùng lúc với sửa tên và xóa: không bên nào được deadlock. */
    @Test
    void suaVaXoaSongSongVoiXuLyNenKhongDeadlock() throws Exception {
        var a = account();
        var bytes = pdf(line(1), line(2), line(3));
        var seed = upload(a, bytes);
        awaitStatus(seed, DocumentStatus.READY);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var random = new java.util.Random(1);
        var loi = new java.util.ArrayList<String>();
        try {
            for (int i = 0; i < 60; i++) {
                var id = i % 3 == 0 ? upload(a, bytes) : seed;
                awaitStatus(id, DocumentStatus.READY);
                boolean moi = i % 2 == 0;
                jdbc.update("update documents set status = ? where id = ?", moi ? "UPLOADED" : "PROCESSING", id);
                int delay = random.nextInt(25);
                var job = pool.submit(() -> {
                    if (moi) processor.processNew(id);
                    else processor.processClaimed(id);
                });
                boolean xoa = i % 3 == 0;
                var request = pool.submit(() -> {
                    Thread.sleep(delay);
                    var builder = xoa ? delete("/api/documents/" + id)
                            : patch("/api/documents/" + id).contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"title\":\"t\"}");
                    return mvc.perform(builder.header("Authorization", a.bearer())).andReturn().getResponse().getStatus();
                });
                job.get();
                int status = request.get();
                if (status >= 300) loi.add("request " + status);
                if (!xoa && !"READY".equals(row(id).get("status"))) loi.add("tài liệu " + row(id));
            }
        } finally {
            pool.shutdown();
        }
        assertThat(loi).isEmpty();
    }

    private void thatBai(Account a, byte[] bytes, String code, String message) throws Exception {
        var id = upload(a, bytes);
        awaitStatus(id, DocumentStatus.FAILED);
        assertThat(row(id)).containsEntry("error_code", code);
        assertThat((String) row(id).get("error_message")).contains(message);
        assertThat(chunkCount(id)).isZero();
        // tài liệu lỗi vẫn xem được trong viewer
        assertThat(mvc.perform(get("/api/documents/" + id + "/file").header("Authorization", a.bearer()))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void banScanItChuBaoNoTextLayer() throws Exception {
        var a = account();
        var scan = "PDF này là bản scan (không có lớp chữ), hiện chưa được hỗ trợ";
        thatBai(a, pdf("", ""), "NO_TEXT_LAYER", scan);
        // chỉ có số trang/đóng dấu: trung bình dưới 50 ký tự mỗi trang
        thatBai(a, pdf("Scanned by CamScanner 1", "Scanned by CamScanner 2"), "NO_TEXT_LAYER", scan);
    }

    @Test
    void trungBinhDuNamMuoiKyTuThiChapNhanDuCoTrangTrang() throws Exception {
        var id = upload(account(), pdf(line(1) + " " + line(1), ""));
        awaitStatus(id, DocumentStatus.READY);
    }

    @Test
    void pdfCoMatKhauVaQua300TrangBaoDungThongBao() throws Exception {
        var a = account();
        try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("chu", "mat-khau", new AccessPermission()));
            document.save(out);
            thatBai(a, out.toByteArray(), "ENCRYPTED", "File được bảo vệ bằng mật khẩu");
        }
        var pages = new String[301];
        java.util.Arrays.fill(pages, "");
        thatBai(a, pdf(pages), "TOO_MANY_PAGES", "Tài liệu vượt quá 300 trang");
    }

    /** US-17.1 và US-17.3: nhiều trang, header lặp bị loại, mỗi chunk chỉ chứa chữ của đúng trang đó. */
    @Test
    void muoiTrangCoHeaderLapMoiChunkDungTrang() throws Exception {
        var pages = java.util.stream.IntStream.rangeClosed(1, 10)
                .mapToObj(n -> "Dai hoc ABC\nMarker-" + n + "- " + line(n) + "\n" + line(n))
                .toArray(String[]::new);
        var id = upload(account(), pdf(pages));
        awaitStatus(id, DocumentStatus.READY);

        assertThat(row(id)).containsEntry("page_count", 10);
        var chunks = jdbc.queryForList(
                "select page_number, content from document_chunks where document_id = ? order by chunk_index", id);
        assertThat(chunks).hasSize(10).allSatisfy(c -> {
            var content = (String) c.get("content");
            assertThat(content).contains("Marker-" + c.get("page_number") + "-").doesNotContain("Dai hoc ABC");
            assertThat(content.split("Marker-")).hasSize(2);
        });
        assertThat(chunks).extracting(c -> c.get("page_number")).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @Test
    void chunkCoEmbeddingVaTenModel() throws Exception {
        var id = upload(account(), pdf(line(1), line(2)));
        awaitStatus(id, DocumentStatus.READY);

        var rows = jdbc.queryForList(
                "select embedding, embedding_model from document_chunks where document_id = ?", id);
        assertThat(jdbc.queryForList("select operation from ai_usage_logs where document_id = ?", String.class, id))
                .containsExactly("EMBEDDING");
        assertThat(rows).hasSize(2).allSatisfy(r -> {
            assertThat((byte[]) r.get("embedding")).hasSize(8);
            assertThat(r.get("embedding_model")).isEqualTo("gemini-embedding-001");
        });
    }

    /** US-16.4: Gemini lỗi thì FAILED, không để lại chunk; xử lý lại khi Gemini chạy được thì READY, không trùng. */
    @Test
    void geminiLoiThiFailedRoiXuLyLaiThanhReady() throws Exception {
        doThrow(new IllegalStateException("503")).when(embeddingModel).embed(anyList());
        var a = account();
        var id = upload(a, pdf(line(1), line(2)));
        awaitStatus(id, DocumentStatus.FAILED);
        assertThat(row(id)).containsEntry("error_code", "AI_UNAVAILABLE");
        assertThat((String) row(id).get("error_message")).contains("Xử lý lại");
        assertThat(chunkCount(id)).isZero();

        geminiGia();
        assertThat(reprocess(a, id).getStatus()).isEqualTo(202);
        awaitStatus(id, DocumentStatus.READY);
        assertThat(chunkCount(id)).isEqualTo(2);
        assertThat(row(id)).containsEntry("error_code", null);
    }

    /** Nhiều người dùng cùng lúc gắn tag, xử lý lại, tải lên và xóa: không được có deadlock (500). */
    @Test
    void ganTagXuLyLaiVaXoaSongSongKhongLoi() throws Exception {
        var jobs = new java.util.ArrayList<java.util.concurrent.Callable<String>>();
        for (int u = 0; u < 4; u++) {
            var a = account();
            for (int d = 0; d < 3; d++) {
                var id = upload(a, pdf(line(1), line(2)));
                boolean removed = d == 2;
                for (int i = 0; i < 6; i++) {
                    var tags = List.of("chung", "t" + i, "d" + d + i % 2);
                    jobs.add(() -> "tag " + mvc.perform(patch("/api/documents/" + id)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsBytes(Map.of("tags", tags)))
                            .header("Authorization", a.bearer())).andReturn().getResponse().getStatus());
                    if (i % 2 == 0) jobs.add(() -> "reprocess " + reprocess(a, id).getStatus());
                }
                if (removed) {
                    jobs.add(() -> "delete " + mvc.perform(delete("/api/documents/" + id)
                            .header("Authorization", a.bearer())).andReturn().getResponse().getStatus());
                }
            }
        }
        java.util.Collections.shuffle(jobs, new java.util.Random(78));
        var results = new java.util.ArrayList<String>();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(12)) {
            for (var result : pool.invokeAll(jobs)) results.add(result.get());
        }

        assertThat(results).contains("tag 200", "delete 204").noneMatch(r -> r.endsWith(" 500"));
        assertThat(jdbc.queryForObject("select count(*) from tags t left join document_tags dt on dt.tag_id = t.id "
                + "where dt.tag_id is null", Integer.class)).isZero();
    }
}
