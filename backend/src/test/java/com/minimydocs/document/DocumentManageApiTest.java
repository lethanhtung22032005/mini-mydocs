package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DocumentManageApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired JdbcTemplate jdbc;
    @Value("${app.storage.dir}") String storageDir;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "m" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private long category(Account a, String name) throws Exception {
        var response = mvc.perform(post("/api/categories").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name, "color", "#112233")))).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private byte[] pdf(String seed) {
        return ("%PDF-1.4 " + seed).getBytes(StandardCharsets.US_ASCII);
    }

    private long upload(Account a, String title, byte[] content, Long categoryId) throws Exception {
        var request = multipart("/api/documents").file(new MockMultipartFile("file", title + ".pdf", "application/pdf", content));
        if (categoryId != null) {
            request.param("categoryId", String.valueOf(categoryId));
        }
        var response = mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private long upload(Account a, String title) throws Exception {
        return upload(a, title, pdf(UUID.randomUUID().toString()), null);
    }

    private MockHttpServletResponse show(Account a, long id) throws Exception {
        return mvc.perform(get("/api/documents/" + id).header("Authorization", a.bearer())).andReturn().getResponse();
    }

    private MockHttpServletResponse change(Account a, long id, String body) throws Exception {
        return mvc.perform(patch("/api/documents/" + id).header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }

    private MockHttpServletResponse remove(Account a, long id) throws Exception {
        return mvc.perform(delete("/api/documents/" + id).header("Authorization", a.bearer())).andReturn()
                .getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).path("code").asText()).isEqualTo(code);
    }

    private boolean fileExists(long documentId) {
        var path = documents.findById(documentId).orElseThrow().getStoragePath();
        return Files.exists(Path.of(storageDir).toAbsolutePath().normalize().resolve(path));
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/documents/1")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(delete("/api/documents/1")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(patch("/api/documents/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void xemChiTiet() throws Exception {
        var a = account();
        var cat = category(a, "Học");
        var id = upload(a, "Giáo trình", pdf("x"), cat);

        var response = show(a, id);

        assertThat(response.getStatus()).isEqualTo(200);
        var doc = body(response);
        assertThat(doc.path("id").asLong()).isEqualTo(id);
        assertThat(doc.path("title").asText()).isEqualTo("Giáo trình");
        assertThat(doc.path("category").path("name").asText()).isEqualTo("Học");
        assertThat(doc.has("storagePath")).isFalse();
        assertThat(doc.has("checksumSha256")).isFalse();
    }

    @Test
    void nguoiKhacHoacKhongCoTra404ChoCaBaThaoTac() throws Exception {
        var a = account();
        var b = account();
        var id = upload(a, "Của A");

        for (var target : new long[] {id, 999_999_999L}) {
            assertError(show(b, target), 404, "NOT_FOUND");
            assertError(change(b, target, "{\"title\":\"Chiếm\"}"), 404, "NOT_FOUND");
            assertError(remove(b, target), 404, "NOT_FOUND");
        }
        assertThat(body(show(a, id)).path("title").asText()).isEqualTo("Của A");
        assertThat(fileExists(id)).isTrue();
    }

    @Test
    void doiTenCoTrimVaGiuNguyenKhiKhongGui() throws Exception {
        var a = account();
        var id = upload(a, "Cũ");

        var renamed = change(a, id, "{\"title\":\"  Tên mới  \"}");
        assertThat(renamed.getStatus()).isEqualTo(200);
        assertThat(body(renamed).path("title").asText()).isEqualTo("Tên mới");
        assertThat(body(renamed).path("originalName").asText()).isEqualTo("Cũ.pdf");

        var unchanged = change(a, id, "{}");
        assertThat(unchanged.getStatus()).isEqualTo(200);
        assertThat(body(unchanged).path("title").asText()).isEqualTo("Tên mới");
    }

    @Test
    void tenKhongHopLeTra400VaKhongDoiGi() throws Exception {
        var a = account();
        var id = upload(a, "Giữ");

        for (var bad : new String[] {"{\"title\":\"\"}", "{\"title\":\"   \"}", "{\"title\":null}",
                "{\"title\":\"" + "x".repeat(256) + "\"}", "{\"title\":[1]}", "{\"title\":{\"a\":1}}",
                "{\"title\":\"a\\u0000b\"}"}) {
            assertError(change(a, id, bad), 400, "VALIDATION_ERROR");
        }
        assertThat(body(show(a, id)).path("title").asText()).isEqualTo("Giữ");
    }

    @Test
    void bodyKhongPhaiObjectHoacHongTra400() throws Exception {
        var a = account();
        var id = upload(a, "Giữ");

        for (var bad : new String[] {"[]", "\"x\"", "123", "{", ""}) {
            assertThat(change(a, id, bad).getStatus()).isEqualTo(400);
        }
    }

    @Test
    void doiDanhMucVaBoDanhMucBangNull() throws Exception {
        var a = account();
        var cat = category(a, "Việc");
        var id = upload(a, "Tài liệu");

        var moved = change(a, id, "{\"categoryId\":" + cat + "}");
        assertThat(moved.getStatus()).isEqualTo(200);
        assertThat(body(moved).path("category").path("id").asLong()).isEqualTo(cat);

        var kept = change(a, id, "{\"title\":\"Đổi tên\"}");
        assertThat(body(kept).path("category").path("id").asLong()).isEqualTo(cat);

        var cleared = change(a, id, "{\"categoryId\":null}");
        assertThat(cleared.getStatus()).isEqualTo(200);
        assertThat(body(cleared).path("category").isNull()).isTrue();
        assertThat(body(show(a, id)).path("category").isNull()).isTrue();
    }

    @Test
    void danhMucCuaNguoiKhacHoacKhongCoTra404VaKhongDoiGi() throws Exception {
        var a = account();
        var b = account();
        var ofB = category(b, "Của B");
        var mine = category(a, "Của A");
        var id = upload(a, "Tài liệu", pdf("k"), mine);

        assertError(change(a, id, "{\"categoryId\":" + ofB + "}"), 404, "NOT_FOUND");
        assertError(change(a, id, "{\"categoryId\":999999999,\"title\":\"Mới\"}"), 404, "NOT_FOUND");

        var doc = body(show(a, id));
        assertThat(doc.path("category").path("id").asLong()).isEqualTo(mine);
        assertThat(doc.path("title").asText()).isEqualTo("Tài liệu");
    }

    @Test
    void categoryIdSaiKieuTra400() throws Exception {
        var a = account();
        var id = upload(a, "Tài liệu");

        for (var bad : new String[] {"{\"categoryId\":\"abc\"}", "{\"categoryId\":1.5}", "{\"categoryId\":[1]}",
                "{\"categoryId\":true}", "{\"categoryId\":-1}"}) {
            assertThat(change(a, id, bad).getStatus()).isEqualTo(400);
        }
    }

    @Test
    void xoaMatBanGhiFileVaDuLieuLienQuan() throws Exception {
        var a = account();
        var id = upload(a, "Sắp xóa");
        assertThat(fileExists(id)).isTrue();
        var storagePath = documents.findById(id).orElseThrow().getStoragePath();
        jdbc.update("insert into document_chunks (document_id, page_number, chunk_index, content, token_count) "
                + "values (?, 1, 0, 'x', 1)", id);
        jdbc.update("insert into chat_sessions (user_id, document_id) values (?, ?)", a.id(), id);

        assertThat(remove(a, id).getStatus()).isEqualTo(204);

        assertThat(documents.findById(id)).isEmpty();
        assertThat(Files.exists(Path.of(storageDir).toAbsolutePath().normalize().resolve(storagePath))).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from document_chunks where document_id = ?", Long.class, id))
                .isZero();
        assertThat(jdbc.queryForObject("select count(*) from chat_sessions where document_id = ?", Long.class, id))
                .isZero();
        assertError(remove(a, id), 404, "NOT_FOUND");
        assertError(show(a, id), 404, "NOT_FOUND");
    }

    @Test
    void xoaXongTaiLaiCungFileKhongBiBaoTrungVaTraLaiHanMuc() throws Exception {
        var a = account();
        var content = pdf("lap lai");
        var id = upload(a, "Lần một", content, null);
        assertThat(remove(a, id).getStatus()).isEqualTo(204);

        var again = upload(a, "Lần hai", content, null);

        assertThat(again).isNotEqualTo(id);
    }

    @Test
    void xoaSongSongChiMotCaiThanhCong() throws Exception {
        var a = account();
        var id = upload(a, "Song song");
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(5);
        try {
            var tasks = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (var i = 0; i < 5; i++) {
                Callable<Integer> task = () -> {
                    start.await();
                    return remove(a, id).getStatus();
                };
                tasks.add(pool.submit(task));
            }
            start.countDown();
            var deleted = 0;
            for (var task : tasks) {
                var status = task.get();
                assertThat(status).isIn(204, 404);
                if (status == 204) {
                    deleted++;
                }
            }
            assertThat(deleted).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Chạy hai thao tác cùng lúc, trả về mã trạng thái của từng thao tác. */
    private int[] together(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> a = () -> { start.await(); return first.call(); };
            Callable<Integer> b = () -> { start.await(); return second.call(); };
            var fa = pool.submit(a);
            var fb = pool.submit(b);
            start.countDown();
            return new int[] {fa.get(), fb.get()};
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void suaVaXoaTaiLieuDongThoiKhongBaoLoi500() throws Exception {
        var a = account();
        for (var i = 0; i < 25; i++) {
            var id = upload(a, "Đua " + i);
            var r = together(() -> change(a, id, "{\"title\":\"Mới\"}").getStatus(), () -> remove(a, id).getStatus());
            assertThat(r[0]).isIn(200, 404);
            assertThat(r[1]).isEqualTo(204);
        }
    }

    @Test
    void doiDanhMucVaXoaDanhMucDongThoiKhongBaoLoi500() throws Exception {
        var a = account();
        for (var i = 0; i < 25; i++) {
            var cat = category(a, "Đua " + i);
            var id = upload(a, "Tài liệu " + i);
            var r = together(() -> change(a, id, "{\"categoryId\":" + cat + "}").getStatus(),
                    () -> mvc.perform(delete("/api/categories/" + cat).header("Authorization", a.bearer()))
                            .andReturn().getResponse().getStatus());
            assertThat(r[0]).isIn(200, 404);
            assertThat(r[1]).isEqualTo(204);
            // Dù thứ tự nào, danh mục đã xóa thì tài liệu không được trỏ tới nó
            assertThat(body(show(a, id)).path("category").isNull()).isTrue();
        }
    }
}
