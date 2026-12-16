package com.minimydocs.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class BlankInputApiTest extends MySqlTest {
    private static final String BLANK = "\u00a0\u200b\u3000";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private int send(MockHttpServletRequestBuilder request, String bearer, Map<String, String> body) throws Exception {
        if (bearer != null) request.header("Authorization", bearer);
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void chuoiChiGomKyTuTrangUnicodeBiTuChoi() throws Exception {
        var email = "b" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        assertThat(send(post("/api/auth/register"), null,
                Map.of("email", email, "fullName", BLANK, "password", "Matkhau123"))).isEqualTo(400);
        assertThat(send(post("/api/auth/register"), null,
                Map.of("email", email, "fullName", "An", "password", "Matkhau123"))).isEqualTo(201);
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var bearer = "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText();

        assertThat(send(post("/api/categories"), bearer, Map.of("name", BLANK, "color", "#112233"))).isEqualTo(400);
        assertThat(send(patch("/api/documents/1"), bearer, Map.of("title", BLANK))).isEqualTo(400);
        assertThat(send(post("/api/chat/sessions/1/messages"), bearer, Map.of("question", BLANK))).isEqualTo(400);
    }
}
