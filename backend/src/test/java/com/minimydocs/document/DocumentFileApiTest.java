package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

@SpringBootTest
@AutoConfigureMockMvc
class DocumentFileApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Value("${app.storage.dir}") String storageDir;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "f" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private static byte[] content() {
        return ("%PDF-1.4 0123456789abcdefghij" + UUID.randomUUID()).getBytes(StandardCharsets.US_ASCII);
    }

    private long upload(Account a, String name, byte[] content) throws Exception {
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", name, "application/pdf", content))
                .header("Authorization", a.bearer())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private MockHttpServletResponse file(Account a, long id, String query, String range) throws Exception {
        var request = get("/api/documents/" + id + "/file" + query).header("Authorization", a.bearer());
        if (range != null) {
            request.header("Range", range);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/documents/1/file")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void traNguyenVanFilePdfDeXemTrucTiep() throws Exception {
        var a = account();
        var bytes = content();
        var id = upload(a, "Báo cáo.pdf", bytes);

        var response = file(a, id, "", null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsByteArray()).isEqualTo(bytes);
        assertThat(response.getContentType()).isEqualTo("application/pdf");
        assertThat(response.getHeader("Content-Disposition")).startsWith("inline").contains("filename*=UTF-8''");
        assertThat(response.getHeader("Accept-Ranges")).isEqualTo("bytes");
        assertThat(response.getHeader("Cache-Control")).contains("private");
        // File của người dùng mở thẳng trên trình duyệt thì không được chạy script với quyền của trang
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo("sandbox");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @Test
    void downloadTrueTraVeDangTaiXuongVoiTenGoc() throws Exception {
        var a = account();
        var id = upload(a, "Báo cáo.pdf", content());

        var response = file(a, id, "?download=true", null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("Content-Disposition")).startsWith("attachment")
                .contains("B%C3%A1o%20c%C3%A1o.pdf");
        assertThat(file(a, id, "?download=false", null).getHeader("Content-Disposition")).startsWith("inline");
    }

    @Test
    void downloadSaiKieuTra400() throws Exception {
        var a = account();
        var id = upload(a, "a.pdf", content());

        assertThat(file(a, id, "?download=abc", null).getStatus()).isEqualTo(400);
    }

    @Test
    void hoTroRangeTraMotPhan206() throws Exception {
        var a = account();
        var bytes = content();
        var id = upload(a, "range.pdf", bytes);

        var response = file(a, id, "", "bytes=0-9");

        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getContentAsByteArray()).isEqualTo(java.util.Arrays.copyOfRange(bytes, 0, 10));
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 0-9/" + bytes.length);

        var tail = file(a, id, "", "bytes=-5");
        assertThat(tail.getStatus()).isEqualTo(206);
        assertThat(tail.getContentAsByteArray()).isEqualTo(java.util.Arrays.copyOfRange(bytes, bytes.length - 5, bytes.length));
    }

    @Test
    void rangeVuotQuaKichThuocTra416() throws Exception {
        var a = account();
        var bytes = content();
        var id = upload(a, "range.pdf", bytes);

        assertThat(file(a, id, "", "bytes=" + (bytes.length + 100) + "-").getStatus()).isEqualTo(416);
    }

    @Test
    void nguoiKhacHoacKhongCoTra404() throws Exception {
        var a = account();
        var b = account();
        var id = upload(a, "rieng.pdf", content());

        assertThat(file(b, id, "", null).getStatus()).isEqualTo(404);
        assertThat(file(b, id, "?download=true", null).getStatus()).isEqualTo(404);
        assertThat(file(a, 999_999_999L, "", null).getStatus()).isEqualTo(404);
    }

    @Test
    void banGhiConNhungFileMatTra404KhongLoDuongDan() throws Exception {
        var a = account();
        var id = upload(a, "mat.pdf", content());
        var path = documents.findById(id).orElseThrow().getStoragePath();
        Files.delete(Path.of(storageDir).toAbsolutePath().normalize().resolve(path));

        var response = file(a, id, "", null);

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(path).doesNotContain(storageDir);
    }

    @Test
    void tenFileCoKyTuDacBietKhongPhaHeader() throws Exception {
        var a = account();
        var id = upload(a, "a\"b;c d.pdf", content());

        var disposition = file(a, id, "", null).getHeader("Content-Disposition");

        assertThat(disposition).doesNotContain("\r").doesNotContain("\n");
        assertThat(disposition).startsWith("inline");
    }
}
