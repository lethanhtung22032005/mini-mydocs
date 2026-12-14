package com.minimydocs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Chạy server thật: MockMvc không áp giới hạn multipart của Tomcat. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(UploadLimitTest.Cau.class)
class UploadLimitTest extends MySqlTest {

    @TestConfiguration
    static class Cau {
        @Bean
        @Order(0)
        SecurityFilterChain moDuongThu(HttpSecurity http) throws Exception {
            return http.securityMatcher("/api/thu-upload")
                    .csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                    .build();
        }

        @Bean
        NhanFile nhanFile() {
            return new NhanFile();
        }
    }

    @RestController
    static class NhanFile {
        @PostMapping("/api/thu-upload")
        void nhan(@RequestPart("file") MultipartFile file) {}
    }

    @Autowired
    TestRestTemplate http;

    @Test
    void fileQua20MbTra413() {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", new ByteArrayResource(new byte[25 * 1024 * 1024]) {
            @Override
            public String getFilename() {
                return "to.pdf";
            }
        });

        var response = http.postForEntity("/api/thu-upload", form, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(413);
        assertThat(List.of(response.getBody())).first().asString().contains("\"FILE_TOO_LARGE\"");
    }
}
