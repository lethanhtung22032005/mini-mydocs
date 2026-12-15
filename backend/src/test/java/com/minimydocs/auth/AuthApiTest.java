package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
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
}
