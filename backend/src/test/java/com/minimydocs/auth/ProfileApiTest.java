package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.StorageService;
import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class ProfileApiTest extends MySqlTest {

    private static final String PASSWORD = "Matkhau123";
    private static final byte[] PNG = withHeader(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, 1000);
    private static final byte[] JPG = withHeader(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, 1000);
    private static final byte[] GIF = withHeader("GIF89a".getBytes(), 1000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired StorageService storage;

    /** Một phiên đăng nhập: access token và cookie refresh. */
    record Session(String email, String bearer, Cookie refresh) {}

    private static byte[] withHeader(byte[] header, int size) {
        var bytes = new byte[size];
        System.arraycopy(header, 0, bytes, 0, header.length);
        return bytes;
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private MockHttpServletRequestBuilder jsonRequest(MockHttpServletRequestBuilder request, Map<String, ?> body)
            throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private Session register() throws Exception {
        var email = "p" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        send(jsonRequest(post("/api/auth/register"), Map.of("email", email, "fullName", "An", "password", PASSWORD)));
        return login(email, PASSWORD);
    }

    private Session login(String email, String password) throws Exception {
        var response = send(jsonRequest(post("/api/auth/login"), Map.of("email", email, "password", password)));
        assertThat(response.getStatus()).isEqualTo(200);
        return new Session(email, "Bearer " + body(response).path("accessToken").asText(),
                response.getCookie("refresh_token"));
    }

    private MockHttpServletResponse as(Session s, MockHttpServletRequestBuilder request) throws Exception {
        return send(request.header("Authorization", s.bearer()));
    }

    private MockHttpServletResponse changePassword(Session s, String current, String next, Cookie cookie)
            throws Exception {
        var request = jsonRequest(put("/api/profile/password"), Map.of("currentPassword", current, "newPassword", next));
        return as(s, cookie == null ? request : request.cookie(cookie));
    }

    private MockHttpServletResponse upload(Session s, String filename, String contentType, byte[] content)
            throws Exception {
        return as(s, multipart("/api/profile/avatar").file(new MockMultipartFile("file", filename, contentType, content)));
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).path("code").asText()).isEqualTo(code);
    }

    private boolean canRefresh(Cookie cookie) throws Exception {
        return send(post("/api/auth/refresh").cookie(cookie)).getStatus() == 200;
    }

    @Test
    void chuaDangNhapTraBaMuoiMotOMoiEndpoint() throws Exception {
        for (var request : new MockHttpServletRequestBuilder[] {get("/api/profile"), put("/api/profile"),
                put("/api/profile/password"), get("/api/profile/avatar"), multipart("/api/profile/avatar")}) {
            assertThat(send(request).getStatus()).isEqualTo(401);
        }
    }

    @Test
    void xemHoSoCoDungLuongDaDungVaHanMuc() throws Exception {
        var s = register();
        var empty = as(s, get("/api/profile"));
        assertThat(empty.getStatus()).isEqualTo(200);
        assertThat(body(empty).path("email").asText()).isEqualTo(s.email());
        assertThat(body(empty).path("fullName").asText()).isEqualTo("An");
        assertThat(body(empty).path("aiLanguage").asText()).isEqualTo("vi");
        assertThat(body(empty).path("hasAvatar").asBoolean(true)).isFalse();
        assertThat(body(empty).path("usedBytes").asLong(-1)).isZero();
        assertThat(body(empty).path("quotaBytes").asLong()).isEqualTo(500L * 1024 * 1024);
        assertThat(body(empty).has("passwordHash")).isFalse();

        var doc = new Document();
        doc.setUser(users.findByEmail(s.email()).orElseThrow());
        doc.setTitle("t");
        doc.setOriginalName("t.pdf");
        doc.setStoragePath("x/t.pdf");
        doc.setSizeBytes(120);
        doc.setChecksumSha256("a".repeat(64));
        documents.save(doc);

        assertThat(body(as(s, get("/api/profile"))).path("usedBytes").asLong()).isEqualTo(120);
    }

    @Test
    void suaTenVaNgonNguTungPhanKhongDoiEmail() throws Exception {
        var s = register();

        var changed = as(s, jsonRequest(put("/api/profile"),
                Map.of("fullName", "  Lê Văn Bình ", "aiLanguage", "en", "email", "khac@mail.com")));
        assertThat(changed.getStatus()).isEqualTo(200);
        assertThat(body(changed).path("fullName").asText()).isEqualTo("Lê Văn Bình");
        assertThat(body(changed).path("aiLanguage").asText()).isEqualTo("en");
        assertThat(body(changed).path("email").asText()).isEqualTo(s.email());

        var onlyName = as(s, jsonRequest(put("/api/profile"), Map.of("fullName", "Chi")));
        assertThat(body(onlyName).path("aiLanguage").asText()).isEqualTo("en");
        assertThat(body(as(s, jsonRequest(put("/api/profile"), Map.of("aiLanguage", "ja")))).path("aiLanguage").asText())
                .isEqualTo("ja");
        assertThat(body(as(s, jsonRequest(put("/api/profile"), Map.of()))).path("fullName").asText()).isEqualTo("Chi");
    }

    @Test
    void suaHoSoSaiDuLieuTra400() throws Exception {
        var s = register();
        for (var bad : new Map<?, ?>[] {Map.of("fullName", "   "), Map.of("fullName", "a".repeat(101)),
                Map.of("aiLanguage", "fr"), Map.of("aiLanguage", "")}) {
            assertError(as(s, jsonRequest(put("/api/profile"), Map.copyOf((Map<String, ?>) bad))), 400, "VALIDATION_ERROR");
        }
        assertThat(body(as(s, get("/api/profile"))).path("fullName").asText()).isEqualTo("An");
    }

    @Test
    void doiMatKhauThanhCongThuHoiPhienKhacGiuPhienHienTai() throws Exception {
        var s = register();
        var other = login(s.email(), PASSWORD);

        var response = changePassword(s, PASSWORD, "Matkhaumoi456", s.refresh());

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(canRefresh(other.refresh())).isFalse();
        assertThat(canRefresh(s.refresh())).isTrue();
        assertThat(send(jsonRequest(post("/api/auth/login"), Map.of("email", s.email(), "password", PASSWORD)))
                .getStatus()).isEqualTo(401);
        login(s.email(), "Matkhaumoi456");
    }

    @Test
    void doiMatKhauKhongCoCookieThuHoiTatCa() throws Exception {
        var s = register();

        assertThat(changePassword(s, PASSWORD, "Matkhaumoi456", null).getStatus()).isEqualTo(204);

        assertThat(canRefresh(s.refresh())).isFalse();
    }

    @Test
    void doiMatKhauSaiDuLieuTra400() throws Exception {
        var s = register();

        var wrong = changePassword(s, "Sai-mat-khau-1", "Matkhaumoi456", s.refresh());
        assertError(wrong, 400, "VALIDATION_ERROR");
        assertThat(body(wrong).path("details").path("currentPassword").asText()).isEqualTo("Mật khẩu hiện tại không đúng");
        assertThat(body(wrong).path("details").path("currentPassword").asText()).isNotEmpty();
        for (var weak : new String[] {"ngan1", "chichuchucai", "12345678", "a1" + "x".repeat(71)}) {
            var response = changePassword(s, PASSWORD, weak, s.refresh());
            assertError(response, 400, "VALIDATION_ERROR");
            assertThat(body(response).path("details").path("newPassword").asText()).as(weak).isNotEmpty();
        }
        assertError(changePassword(s, "a1" + "x".repeat(98), "Matkhaumoi456", null), 400, "VALIDATION_ERROR");
        assertThat(canRefresh(s.refresh())).isTrue();
        login(s.email(), PASSWORD);
    }

    @Test
    void nhapSaiMatKhauHienTaiNamLanThiKhoaRiengKhongKhoaDangNhap() throws Exception {
        var s = register();
        for (var i = 0; i < 5; i++) {
            assertError(changePassword(s, "Sai-mat-khau-1", "Matkhaumoi456", null), 400, "VALIDATION_ERROR");
        }

        assertError(changePassword(s, PASSWORD, "Matkhaumoi456", null), 423, "PASSWORD_ATTEMPTS_LOCKED");
        login(s.email(), PASSWORD);
    }

    @Test
    void anhDaiDienJpgPngLuuVaDocLaiDungDinhDang() throws Exception {
        var s = register();
        assertThat(as(s, get("/api/profile/avatar")).getStatus()).isEqualTo(404);

        assertThat(upload(s, "a.png", "image/png", PNG).getStatus()).isEqualTo(204);
        var png = as(s, get("/api/profile/avatar"));
        assertThat(png.getStatus()).isEqualTo(200);
        assertThat(png.getContentType()).isEqualTo("image/png");
        assertThat(png.getContentAsByteArray()).isEqualTo(PNG);
        assertThat(png.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(png.getHeader("Cache-Control")).contains("private");
        assertThat(body(as(s, get("/api/profile"))).path("hasAvatar").asBoolean()).isTrue();

        var oldPath = users.findByEmail(s.email()).orElseThrow().getAvatarPath();
        // Đuôi và content-type bị bỏ qua: nội dung JPG khai báo là .png vẫn là JPG
        assertThat(upload(s, "b.png", "image/png", JPG).getStatus()).isEqualTo(204);
        assertThat(as(s, get("/api/profile/avatar")).getContentType()).isEqualTo("image/jpeg");
        assertThat(users.findByEmail(s.email()).orElseThrow().getAvatarPath()).isNotEqualTo(oldPath);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> storage.load(oldPath))
                .as("file ảnh cũ bị xóa").isInstanceOf(com.minimydocs.common.ApiException.class);
    }

    @Test
    void anhSaiDinhDangHoacQuaLonBiTuChoiVaGiuAnhCu() throws Exception {
        var s = register();
        upload(s, "a.png", "image/png", PNG);
        var tooBig = withHeader(PNG, 2 * 1024 * 1024 + 1);

        for (var bad : new Object[][] {{"a.gif", "image/gif", GIF}, {"a.png", "image/png", "khong phai anh".getBytes()},
                {"a.png", "image/png", tooBig}, {"a.png", "image/png", new byte[0]}}) {
            assertError(upload(s, (String) bad[0], (String) bad[1], (byte[]) bad[2]), 400, "VALIDATION_ERROR");
        }
        assertError(as(s, post("/api/profile/avatar").contentType(MediaType.MULTIPART_FORM_DATA)), 400, "BAD_REQUEST");
        assertThat(Arrays.equals(as(s, get("/api/profile/avatar")).getContentAsByteArray(), PNG)).isTrue();
        assertThat(upload(s, "a.png", "image/png", withHeader(PNG, 2 * 1024 * 1024)).getStatus()).isEqualTo(204);
    }

    @Test
    void anhDaiDienCuaNguoiNayKhongLoSangNguoiKhac() throws Exception {
        var a = register();
        var b = register();
        upload(a, "a.png", "image/png", PNG);

        assertThat(as(b, get("/api/profile/avatar")).getStatus()).isEqualTo(404);
        assertThat(body(as(b, get("/api/profile"))).path("hasAvatar").asBoolean()).isFalse();
    }

    @Test
    void ngoaiNguoiKhongKhoaDuocDoiMatKhauCuaNguoiKhacQuaEndpointDangNhap() throws Exception {
        var victim = register();
        var victimId = users.findByEmail(victim.email()).orElseThrow().getId();

        for (var i = 0; i < 6; i++) {
            var response = send(jsonRequest(post("/api/auth/login"),
                    Map.of("email", "pw:" + victimId, "password", "bat-ky-1")));
            assertError(response, 400, "VALIDATION_ERROR");
        }

        assertThat(changePassword(victim, PASSWORD, "Matkhaumoi456", null).getStatus()).isEqualTo(204);
    }

    @Test
    void avatarKhongPhaiMultipartTra400ChuKhongPhai500() throws Exception {
        var s = register();

        assertError(as(s, post("/api/profile/avatar").contentType(MediaType.APPLICATION_JSON).content("{}")),
                400, "BAD_REQUEST");
        assertError(as(s, post("/api/profile/avatar").contentType(MediaType.TEXT_PLAIN).content("x")),
                400, "BAD_REQUEST");
    }
}
