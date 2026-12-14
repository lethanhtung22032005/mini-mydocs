package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minimydocs.MySqlTest;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@Import(JwtSecurityTest.ToiLaAi.class)
class JwtSecurityTest extends MySqlTest {

    @RestController
    static class ToiLaAi {
        @GetMapping("/api/thu-toi")
        String toi(@AuthenticationPrincipal Jwt jwt) {
            return jwt.getSubject();
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    TokenService tokens;
    @Autowired
    JwtEncoder encoder;
    @Autowired
    PasswordEncoder passwords;

    private static String sign(JwtEncoder with, Instant expiresAt) {
        var claims = JwtClaimsSet.builder().subject("42")
                .issuedAt(expiresAt.minusSeconds(900)).expiresAt(expiresAt).build();
        return with.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private void assertRejected(String token) throws Exception {
        mvc.perform(get("/api/thu-toi").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tokenHopLeChoBietUserId() throws Exception {
        mvc.perform(get("/api/thu-toi").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken(42)))
                .andExpect(status().isOk())
                .andExpect(content().string("42"));
    }

    @Test
    void tokenHetHanSaiChuKyHoacRacBiTuChoi() throws Exception {
        assertRejected(sign(encoder, Instant.now().minusSeconds(3600)));
        var otherKey = new SecretKeySpec("mot-khoa-khac-hoan-toan-0123456789".getBytes(), "HmacSHA256");
        assertRejected(sign(new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)), Instant.now().plusSeconds(600)));
        assertRejected("rac");
    }

    @Test
    void endpointCongKhaiKhongBiChanDuGuiKemTokenHong() throws Exception {
        for (var path : new String[] {"/api/auth/register", "/api/auth/login", "/api/auth/refresh"}) {
            var code = mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer rac"))
                    .andReturn().getResponse().getStatus();
            assertThat(code).as(path).isNotIn(401, 403);
        }
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void matKhauBamBangBcrypt() {
        var hash = passwords.encode("matkhau123");

        assertThat(hash).startsWith("$2").isNotEqualTo("matkhau123");
        assertThat(passwords.matches("matkhau123", hash)).isTrue();
        assertThat(passwords.matches("matkhau124", hash)).isFalse();
    }
}
