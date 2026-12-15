package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest extends MySqlTest {

    private static final String PASSWORD = "Matkhau123";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder passwords;
    @Autowired
    LoginAttemptRepository attempts;
    @Autowired
    TokenService tokens;

    // Database dùng chung giữa các test nên mỗi test tự dùng email riêng
    private static String newEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletRequestBuilder postJson(String path, Map<String, String> body) throws Exception {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private MockHttpServletResponse register(String email, String fullName, String password) throws Exception {
        return send(postJson("/api/auth/register",
                Map.of("email", email, "fullName", fullName, "password", password)));
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).path("code").asText()).isEqualTo(code);
    }

    private static <T> List<T> concurrently(int times, Callable<T> call) throws Exception {
        try (var pool = Executors.newFixedThreadPool(times)) {
            var results = pool.invokeAll(java.util.Collections.nCopies(times, call));
            var values = new java.util.ArrayList<T>();
            for (var result : results) {
                values.add(result.get());
            }
            return values;
        }
    }

    @Test
    void dangKyTaoTaiKhoanVaBamMatKhau() throws Exception {
        var email = newEmail();

        var response = register("  " + email + " ", "  Nguyễn An ", PASSWORD);

        assertThat(response.getStatus()).isEqualTo(201);
        var created = body(response);
        var user = users.findByEmail(email).orElseThrow();
        assertThat(created.path("id").asLong()).isEqualTo(user.getId());
        assertThat(created.path("email").asText()).isEqualTo(email);
        assertThat(created.path("fullName").asText()).isEqualTo("Nguyễn An");
        assertThat(created.path("hasAvatar").asBoolean(true)).isFalse();
        assertThat(created.size()).as("chỉ id, email, fullName, hasAvatar").isEqualTo(4);
        assertThat(passwords.matches(PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(user.getAiLanguage()).isEqualTo("vi");
    }

    @Test
    void dangKyEmailTrungKhacHoaThuongTra409() throws Exception {
        var email = newEmail();
        register(email, "An", PASSWORD);

        assertError(register(email.toUpperCase(), "An", PASSWORD), 409, "EMAIL_EXISTS");
    }

    @Test
    void dangKyCungLucCungEmailChiMotCaiThanhCong() throws Exception {
        var email = newEmail();

        var statuses = concurrently(2, () -> register(email, "An", PASSWORD).getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    void dangKyMatKhauYeuTra400TaiTruongPassword() throws Exception {
        // 73 byte: vượt giới hạn BCrypt
        for (var weak : new String[] {"ngan1", "chichuchucai", "12345678", "a1" + "x".repeat(71)}) {
            var response = register(newEmail(), "An", weak);

            assertError(response, 400, "VALIDATION_ERROR");
            assertThat(body(response).path("details").path("password").asText()).as(weak).isNotEmpty();
        }
        assertThat(register(newEmail(), "An", "mật khẩu 1").getStatus()).isEqualTo(201);
    }

    @Test
    void dangKyDuLieuSaiTra400() throws Exception {
        assertError(register("khong-phai-email", "An", PASSWORD), 400, "VALIDATION_ERROR");
        assertError(register("a".repeat(60) + "@" + ("b".repeat(60) + ".").repeat(4) + "com", "An", PASSWORD),
                400, "VALIDATION_ERROR");
        assertError(register(newEmail(), "   ", PASSWORD), 400, "VALIDATION_ERROR");
        assertError(register(newEmail(), "a".repeat(101), PASSWORD), 400, "VALIDATION_ERROR");
        assertError(send(postJson("/api/auth/register", Map.of())), 400, "VALIDATION_ERROR");
    }

    private MockHttpServletResponse login(String email, String password) throws Exception {
        return send(postJson("/api/auth/login", Map.of("email", email, "password", password)));
    }

    private String registered() throws Exception {
        var email = newEmail();
        register(email, "An", PASSWORD);
        return email;
    }

    private void failLogins(String email, int times) throws Exception {
        for (var i = 0; i < times; i++) {
            assertError(login(email, "sai-mat-khau-1"), 401, "INVALID_CREDENTIALS");
        }
    }

    @Test
    void dangNhapTraAccessTokenVaCookieRefresh() throws Exception {
        var email = registered();

        var response = login(" " + email.toUpperCase() + " ", PASSWORD);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("expiresIn").asInt()).isEqualTo(900);
        var bearer = "Bearer " + body(response).path("accessToken").asText();
        // Đường dẫn không tồn tại: token hợp lệ thì qua được lớp bảo mật và nhận 404
        assertThat(send(get("/api/khong-ton-tai").header("Authorization", bearer)).getStatus()).isEqualTo(404);
        assertThat(response.getHeader("Set-Cookie"))
                .startsWith("refresh_token=")
                .contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800")
                .doesNotContain("Secure");
    }

    @Test
    void dangNhapSaiTraCungMotLoi() throws Exception {
        var email = registered();

        var wrongPassword = login(email, "sai-mat-khau-1");
        var unknownEmail = login(newEmail(), PASSWORD);

        assertError(wrongPassword, 401, "INVALID_CREDENTIALS");
        assertError(unknownEmail, 401, "INVALID_CREDENTIALS");
        assertThat(body(wrongPassword).path("message")).isEqualTo(body(unknownEmail).path("message"));
        assertThat(wrongPassword.getHeader("Set-Cookie")).isNull();
        assertError(login(email, "a1" + "x".repeat(98)), 401, "INVALID_CREDENTIALS");
        assertError(login("a".repeat(300), PASSWORD), 400, "VALIDATION_ERROR");
    }

    @Test
    void dangNhapSaiNamLanThiKhoaKeCaDungMatKhau() throws Exception {
        for (var email : new String[] {registered(), newEmail()}) {
            failLogins(email, 5);

            assertError(login(email.toUpperCase(), PASSWORD), 423, "ACCOUNT_LOCKED");
            var lock = attempts.findById(email).orElseThrow().getLockedUntil();
            assertThat(lock).isBetween(Instant.now().plusSeconds(14 * 60), Instant.now().plusSeconds(15 * 60));
        }
    }

    @Test
    void dangNhapDuocSauKhiHetKhoaVaXoaBoDem() throws Exception {
        var email = registered();
        failLogins(email, 5);
        var attempt = attempts.findById(email).orElseThrow();
        attempt.setLockedUntil(Instant.now().minusSeconds(1));
        attempts.save(attempt);

        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(200);
        assertThat(attempts.findById(email)).isEmpty();
    }

    @Test
    void dangNhapHetKhoaRoiSaiTiepThiDemLaiTuDau() throws Exception {
        var email = registered();
        failLogins(email, 5);
        var attempt = attempts.findById(email).orElseThrow();
        attempt.setLockedUntil(Instant.now().minusSeconds(1));
        attempts.save(attempt);

        failLogins(email, 5);
        assertError(login(email, PASSWORD), 423, "ACCOUNT_LOCKED");
    }

    @Test
    void dangNhapDungGiuaChungThiDemLai() throws Exception {
        var email = registered();
        failLogins(email, 4);
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(200);

        failLogins(email, 5);
    }

    @Test
    void doanMatKhauSongSongChiDuocNamLan() throws Exception {
        var email = registered();

        var statuses = concurrently(10, () -> login(email, "sai-mat-khau-1").getStatus());

        assertThat(statuses).filteredOn(s -> s == 401).hasSize(5);
        assertThat(statuses).filteredOn(s -> s == 423).hasSize(5);
    }

    private Cookie loginCookie(String email) throws Exception {
        return login(email, PASSWORD).getCookie("refresh_token");
    }

    private MockHttpServletResponse refresh(Cookie cookie) throws Exception {
        var request = post("/api/auth/refresh");
        return send(cookie == null ? request : request.cookie(cookie));
    }

    @Test
    void refreshCapTokenMoiVaThuHoiTokenCu() throws Exception {
        var old = loginCookie(registered());

        var response = refresh(old);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("accessToken").asText()).isNotEmpty();
        assertThat(body(response).path("expiresIn").asInt()).isEqualTo(900);
        var next = response.getCookie("refresh_token");
        assertThat(next.getValue()).isNotEqualTo(old.getValue());
        assertThat(response.getHeader("Set-Cookie")).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth");
        assertError(refresh(old), 401, "UNAUTHORIZED");
        assertThat(refresh(next).getStatus()).isEqualTo(200);
    }

    @Test
    void refreshKhongBiChanBoiAccessTokenHong() throws Exception {
        var cookie = loginCookie(registered());

        var response = send(post("/api/auth/refresh").cookie(cookie).header("Authorization", "Bearer rac"));

        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void refreshKhongCoCookieTra401() throws Exception {
        assertError(refresh(null), 401, "UNAUTHORIZED");
    }

    @Test
    void dangXuatThuHoiRefreshTokenVaXoaCookie() throws Exception {
        var email = registered();
        var session = login(email, PASSWORD);
        var cookie = session.getCookie("refresh_token");
        var bearer = "Bearer " + body(session).path("accessToken").asText();

        var response = send(post("/api/auth/logout").header("Authorization", bearer).cookie(cookie));

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(response.getHeader("Set-Cookie"))
                .startsWith("refresh_token=;")
                .contains("Max-Age=0", "Path=/api/auth");
        assertError(refresh(cookie), 401, "UNAUTHORIZED");
    }

    @Test
    void meTraThongTinNguoiDangNhap() throws Exception {
        var email = registered();
        var bearer = "Bearer " + body(login(email, PASSWORD)).path("accessToken").asText();

        var response = send(get("/api/auth/me").header("Authorization", bearer));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("email").asText()).isEqualTo(email);
        assertThat(body(response).path("fullName").asText()).isEqualTo("An");
        assertThat(body(response).size()).isEqualTo(4);
    }

    @Test
    void meCuaTaiKhoanKhongConTra401() throws Exception {
        var bearer = "Bearer " + tokens.accessToken(Long.MAX_VALUE);

        assertError(send(get("/api/auth/me").header("Authorization", bearer)), 401, "UNAUTHORIZED");
    }
}
