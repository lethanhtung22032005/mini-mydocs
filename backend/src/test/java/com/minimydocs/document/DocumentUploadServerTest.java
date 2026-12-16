package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;

import com.minimydocs.MySqlTest;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;

/** Chạy server thật: MockMvc không đi qua phần xử lý multipart của Tomcat (giới hạn header của từng part). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DocumentUploadServerTest extends MySqlTest {

    @Autowired TestRestTemplate http;

    private String bearer() {
        var email = "s" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        http.postForEntity("/api/auth/register", Map.of("email", email, "fullName", "An", "password", "Matkhau123"),
                String.class);
        @SuppressWarnings("unchecked")
        var login = (Map<String, Object>) http.postForEntity("/api/auth/login",
                Map.of("email", email, "password", "Matkhau123"), Map.class).getBody();
        return "Bearer " + login.get("accessToken");
    }

    private Map<?, ?> upload(String bearer, String filename) {
        var bytes = new byte[100];
        Arrays.fill(bytes, (byte) ' ');
        System.arraycopy("%PDF-1.4".getBytes(StandardCharsets.US_ASCII), 0, bytes, 0, 8);
        // Nội dung khác nhau theo độ dài tên để không bị báo trùng
        bytes[50] = (byte) filename.length();
        bytes[51] = (byte) (filename.length() >> 8);
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Authorization", bearer);
        var response = http.postForEntity("/api/documents", new HttpEntity<>(form, headers), Map.class);
        var body = new java.util.HashMap<Object, Object>(response.getBody());
        body.put("httpStatus", response.getStatusCode().value());
        return body;
    }

    @Test
    void tenFileTiengVietDaiDuocChapNhanVaCatGon() {
        var bearer = bearer();

        var long150 = upload(bearer, "ế".repeat(150) + ".pdf");
        assertThat(long150.get("httpStatus")).isEqualTo(201);

        var long300 = upload(bearer, "ế".repeat(300) + ".pdf");
        assertThat(long300.get("httpStatus")).isEqualTo(201);
        assertThat(((String) long300.get("originalName")).length()).isLessThanOrEqualTo(255);
        assertThat((String) long300.get("originalName")).endsWith(".pdf");
    }

    @Test
    void tenFileQuaDaiKhongBiBaoNhamLaQua20Mb() {
        var bearer = bearer();

        var response = upload(bearer, "😀".repeat(2000) + ".pdf");

        assertThat(response.get("code")).isNotEqualTo("FILE_TOO_LARGE");
        assertThat(response.get("httpStatus")).isIn(201, 400);
    }
}
