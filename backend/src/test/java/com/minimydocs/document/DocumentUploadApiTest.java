package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.category.Category;
import com.minimydocs.category.CategoryRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class DocumentUploadApiTest extends MySqlTest {

    private static final int MB = 1024 * 1024;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired CategoryRepository categories;
    @Autowired StorageService storage;
    @Value("${app.storage.dir}") String storageDir;
    @Value("${app.storage.quota-bytes}") long quota;

    /** `baseFiles`: số file đã có sẵn trong thư mục của id này (thư mục tạm còn sót từ các lần chạy trước). */
    record Account(long id, String bearer, long baseFiles) {}

    private Account account() throws Exception {
        var email = "d" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        var id = users.findByEmail(email).orElseThrow().getId();
        return new Account(id, "Bearer " + token, filesIn(id));
    }

    /** PDF giả đủ để qua kiểm tra đầu file: "%PDF-" rồi nội dung phân biệt theo seed. */
    private static byte[] pdf(int size, String seed) {
        var bytes = new byte[size];
        Arrays.fill(bytes, (byte) ' ');
        var head = ("%PDF-1.4 " + seed).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(head, 0, bytes, 0, Math.min(head.length, size));
        return bytes;
    }

    private MockHttpServletResponse upload(Account a, String filename, byte[] content, String... params)
            throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/documents")
                .file(new MockMultipartFile("file", filename, "application/pdf", content));
        for (var i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).path("code").asText()).isEqualTo(code);
    }

    private static String sha256(byte[] content) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    }

    private long documentCount(Account a) {
        return documents.findAll().stream().filter(d -> d.getUser().getId() == a.id()).count();
    }

    private long storedFileCount(Account a) throws IOException {
        return filesIn(a.id()) - a.baseFiles();
    }

    private long filesIn(long userId) throws IOException {
        var dir = Path.of(storageDir).toAbsolutePath().normalize().resolve(String.valueOf(userId));
        if (!Files.exists(dir)) {
            return 0;
        }
        try (var files = Files.list(dir)) {
            return files.count();
        }
    }

    private void assertNothingSaved(Account a) throws IOException {
        assertThat(documentCount(a)).isZero();
        assertThat(storedFileCount(a)).isZero();
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "a.pdf", "application/pdf", pdf(100, "x")))).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void uploadThanhCongLuuFileVaBanGhi() throws Exception {
        var a = account();
        var content = pdf(5000, "ok");

        var response = upload(a, "Giao trinh CSDL.pdf", content);

        assertThat(response.getStatus()).isEqualTo(201);
        var created = body(response);
        assertThat(created.path("title").asText()).isEqualTo("Giao trinh CSDL");
        assertThat(created.path("originalName").asText()).isEqualTo("Giao trinh CSDL.pdf");
        assertThat(created.path("sizeBytes").asLong()).isEqualTo(5000);
        assertThat(created.path("status").asText()).isEqualTo("UPLOADED");
        assertThat(created.path("category").isNull()).isTrue();
        assertThat(created.path("pageCount").isNull()).isTrue();
        assertThat(created.path("createdAt").asText()).isNotEmpty();
        assertThat(created.has("storagePath")).isFalse();
        assertThat(created.has("checksumSha256")).isFalse();

        var saved = documents.findByIdAndUserId(created.path("id").asLong(), a.id()).orElseThrow();
        assertThat(saved.getStoragePath()).matches(a.id() + "/[0-9a-f-]{36}\\.pdf");
        assertThat(saved.getChecksumSha256()).isEqualTo(sha256(content));
        assertThat(storage.load(saved.getStoragePath()).getContentAsByteArray()).isEqualTo(content);
    }

    @Test
    void uploadVaoDanhMucCuaMinhVaTuChoiDanhMucNguoiKhac() throws Exception {
        var a = account();
        var b = account();
        var mine = new Category();
        mine.setUser(users.getReferenceById(a.id()));
        mine.setName("Học tập");
        mine.setColor("#4F46E5");
        categories.save(mine);

        var ok = upload(a, "a.pdf", pdf(100, "1"), "categoryId", String.valueOf(mine.getId()));
        assertThat(ok.getStatus()).isEqualTo(201);
        assertThat(body(ok).path("category").path("name").asText()).isEqualTo("Học tập");
        assertThat(body(ok).path("category").path("id").asLong()).isEqualTo(mine.getId());

        assertError(upload(b, "a.pdf", pdf(100, "2"), "categoryId", String.valueOf(mine.getId())), 404, "NOT_FOUND");
        assertError(upload(b, "a.pdf", pdf(100, "3"), "categoryId", "999999"), 404, "NOT_FOUND");
        assertNothingSaved(b);
    }

    @Test
    void fileKhongPhaiPdfBiTuChoiVaKhongLuuGi() throws Exception {
        var a = account();
        var png = new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};

        assertError(upload(a, "baocao.docx", pdf(100, "x")), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, "anh.pdf", png), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, "text.pdf", "xin chao, day chi la van ban".getBytes()), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, "ngan.pdf", "%PD".getBytes()), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, "rong.pdf", new byte[0]), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, "khongduoi", pdf(100, "x")), 400, "INVALID_FILE_TYPE");
        assertError(upload(a, ".pdf.exe", pdf(100, "x")), 400, "INVALID_FILE_TYPE");
        assertNothingSaved(a);
    }

    @Test
    void duoiPdfVietHoaVaTenChiCoDuoiDuocChapNhan() throws Exception {
        var a = account();

        var upper = upload(a, "BAO CAO.PDF", pdf(100, "u"));
        assertThat(upper.getStatus()).isEqualTo(201);
        assertThat(body(upper).path("title").asText()).isEqualTo("BAO CAO");

        var bare = upload(a, ".pdf", pdf(100, "v"));
        assertThat(bare.getStatus()).isEqualTo(201);
        assertThat(body(bare).path("title").asText()).isNotBlank();
    }

    @Test
    void qua20MbBiTuChoiDungDuocBangMuc() throws Exception {
        var a = account();

        assertError(upload(a, "lon.pdf", pdf(20 * MB + 1, "big")), 413, "FILE_TOO_LARGE");
        assertNothingSaved(a);
        assertThat(upload(a, "vua.pdf", pdf(20 * MB, "edge")).getStatus()).isEqualTo(201);
    }

    @Test
    void vuotHanMucTra422VaDungNguongThiDuoc() throws Exception {
        var a = account();
        var filler = new Document();
        filler.setUser(users.getReferenceById(a.id()));
        filler.setTitle("f");
        filler.setOriginalName("f.pdf");
        filler.setStoragePath(a.id() + "/f.pdf");
        filler.setSizeBytes(quota - 1000);
        filler.setChecksumSha256("f".repeat(64));
        documents.save(filler);

        var over = upload(a, "a.pdf", pdf(1001, "a"));
        assertError(over, 422, "STORAGE_QUOTA_EXCEEDED");
        assertThat(body(over).path("details").path("quotaBytes").asLong()).isEqualTo(quota);
        assertThat(storedFileCount(a)).isZero();

        assertThat(upload(a, "b.pdf", pdf(1000, "b")).getStatus()).isEqualTo(201);
        assertError(upload(a, "c.pdf", pdf(5, "c")), 422, "STORAGE_QUOTA_EXCEEDED");
    }

    @Test
    void trungSha256CanhBaoVaChoPhepTaiLenVoiCo() throws Exception {
        var a = account();
        var b = account();
        var content = pdf(300, "same");
        var first = upload(a, "Giao trinh CSDL.pdf", content);

        var duplicate = upload(a, "ten khac.pdf", content);
        assertError(duplicate, 409, "DUPLICATE_DOCUMENT");
        assertThat(body(duplicate).path("details").path("title").asText()).isEqualTo("Giao trinh CSDL");
        assertThat(body(duplicate).path("details").path("documentId").asLong())
                .isEqualTo(body(first).path("id").asLong());
        assertThat(documentCount(a)).isEqualTo(1);
        assertThat(storedFileCount(a)).isEqualTo(1);

        assertThat(upload(a, "ten khac.pdf", content, "allowDuplicate", "true").getStatus()).isEqualTo(201);
        assertThat(documentCount(a)).isEqualTo(2);
        // Người khác tải cùng nội dung: không bị cảnh báo, cũng không biết có tài liệu trùng
        assertThat(upload(b, "x.pdf", content).getStatus()).isEqualTo(201);
    }

    @Test
    void tenFileDuocLamSachKhiLuuVaHienThi() throws Exception {
        var a = account();

        var traversal = body(upload(a, "../../etc/evil.pdf", pdf(100, "t")));
        assertThat(traversal.path("originalName").asText()).isEqualTo("evil.pdf");
        var windows = body(upload(a, "C:\\Users\\x\\bao cao.pdf", pdf(100, "w")));
        assertThat(windows.path("originalName").asText()).isEqualTo("bao cao.pdf");
        var control = body(upload(a, "a\u202Eb\u0000c\n.pdf", pdf(100, "c")));
        assertThat(control.path("originalName").asText()).isEqualTo("abc.pdf");
        var longName = body(upload(a, "n".repeat(400) + ".pdf", pdf(100, "l")));
        assertThat(longName.path("originalName").asText().length()).isLessThanOrEqualTo(255).isGreaterThan(200);
        assertThat(longName.path("originalName").asText()).endsWith(".pdf");
        assertThat(longName.path("title").asText().length()).isLessThanOrEqualTo(255);

        for (var node : new JsonNode[] {traversal, windows, control, longName}) {
            var path = documents.findByIdAndUserId(node.path("id").asLong(), a.id()).orElseThrow().getStoragePath();
            assertThat(path).matches(a.id() + "/[0-9a-f-]{36}\\.pdf");
        }
    }

    @Test
    void tenFileChiGomKyTuTrangThiDungTieuDeMacDinh() throws Exception {
        var response = upload(account(), "\u00a0\u3000.pdf", pdf(100, "trang"));

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(json.readTree(response.getContentAsByteArray()).path("title").asText()).isEqualTo("Tài liệu");
    }

    @Test
    void thieuFileHoacThamSoSaiTra400() throws Exception {
        var a = account();

        assertError(mvc.perform(multipart("/api/documents").header("Authorization", a.bearer()))
                .andReturn().getResponse(), 400, "BAD_REQUEST");
        assertError(upload(a, "a.pdf", pdf(100, "x"), "allowDuplicate", "co"), 400, "BAD_REQUEST");
        assertError(upload(a, "a.pdf", pdf(100, "x"), "categoryId", "abc"), 400, "BAD_REQUEST");
        assertNothingSaved(a);
    }

    private java.util.List<MockHttpServletResponse> concurrently(int times, java.util.function.IntFunction<MockHttpServletResponse> call)
            throws Exception {
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(times)) {
            var futures = new java.util.ArrayList<java.util.concurrent.Future<MockHttpServletResponse>>();
            for (var i = 0; i < times; i++) {
                var n = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.apply(n);
                }));
            }
            start.countDown();
            var results = new java.util.ArrayList<MockHttpServletResponse>();
            for (var f : futures) {
                results.add(f.get());
            }
            return results;
        }
    }

    private static MockHttpServletResponse unchecked(java.util.concurrent.Callable<MockHttpServletResponse> call) {
        try {
            return call.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void taiLenSongSongCungNoiDungChiMotCaiThanhCong() throws Exception {
        var a = account();
        var content = pdf(2000, "race-same");

        var results = concurrently(8, n -> unchecked(() -> upload(a, "r" + n + ".pdf", content)));

        assertThat(results).extracting(MockHttpServletResponse::getStatus)
                .containsOnlyOnce(201).filteredOn(code -> code == 409).hasSize(7);
        assertThat(documentCount(a)).isEqualTo(1);
        assertThat(storedFileCount(a)).isEqualTo(1);
    }

    @Test
    void taiLenSongSongKhongVuotHanMuc() throws Exception {
        var a = account();
        var filler = new Document();
        filler.setUser(users.getReferenceById(a.id()));
        filler.setTitle("f");
        filler.setOriginalName("f.pdf");
        filler.setStoragePath(a.id() + "/f.pdf");
        filler.setSizeBytes(quota - 1000);
        filler.setChecksumSha256("f".repeat(64));
        documents.save(filler);

        // Mỗi file 600 byte, khác nội dung nhau: chỉ vừa một file trong 1000 byte còn lại
        var results = concurrently(8, n -> unchecked(() -> upload(a, "q" + n + ".pdf", pdf(600, "quota-" + n))));

        assertThat(results).extracting(MockHttpServletResponse::getStatus)
                .containsOnlyOnce(201).filteredOn(code -> code == 422).hasSize(7);
        assertThat(documents.tongDungLuong(a.id())).isEqualTo(quota - 400);
        assertThat(storedFileCount(a)).isEqualTo(1);
    }
}
