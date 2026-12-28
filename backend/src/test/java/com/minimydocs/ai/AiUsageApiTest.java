package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Thống kê sử dụng AI (FR-PRF-05, FR-DSH-06). */
@SpringBootTest
@AutoConfigureMockMvc
class AiUsageApiTest extends MySqlTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired AiUsageLogRepository logs;
    @Autowired JdbcTemplate jdbc;

    long userId;
    LocalDate today;

    @BeforeEach
    void chuanBi() {
        userId = user();
        today = AiQuota.today(Instant.now());
    }

    private long user() {
        var user = new User();
        user.setEmail("u" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com");
        user.setFullName("An");
        user.setPasswordHash("x");
        return users.save(user).getId();
    }

    private JsonNode usage() throws Exception {
        var response = mvc.perform(get("/api/ai-usage").with(jwt().jwt(j -> j.subject(String.valueOf(userId)))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return json.readTree(response.getContentAsByteArray());
    }

    private void daDung(long user, LocalDate day, String operation, int used) {
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, ?, ?)",
                user, day, operation, used);
    }

    /** @param utc thời điểm lưu trong CSDL (UTC) */
    private void log(long user, LocalDateTime utc, String operation, Integer in, Integer out) {
        jdbc.update("""
                insert into ai_usage_logs (user_id, operation, model, input_tokens, output_tokens, status, created_at)
                values (?, ?, 'm', ?, ?, 'SUCCESS', ?)""", user, operation, in, out, utc);
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/ai-usage")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void nguoiMoiCoDuHanMucVa30NgayBangKhong() throws Exception {
        var body = usage();

        assertThat(body.path("quotas").toString()).isEqualTo("""
                [{"operation":"CHAT","used":0,"limit":50},{"operation":"SUMMARY","used":0,"limit":20},\
                {"operation":"WIKI","used":0,"limit":20}]""");
        assertThat(Instant.parse(body.path("resetAt").asText())).isEqualTo(AiQuota.resetAt(today));
        assertThat(body.path("days")).hasSize(30);
        assertThat(body.path("days").get(0).path("date").asText()).isEqualTo(today.minusDays(29).toString());
        assertThat(body.path("days").get(29).path("date").asText()).isEqualTo(today.toString());
        for (var day : body.path("days")) {
            for (var field : new String[] {"chat", "summary", "wiki", "tokens"}) {
                assertThat(day.path(field).asLong(-1)).as(field).isZero();
            }
        }
    }

    @Test
    void demTheoNgayVaChiCuaMinh() throws Exception {
        daDung(userId, today, "CHAT", 5);
        daDung(userId, today, "WIKI", 2);
        daDung(userId, today.minusDays(29), "SUMMARY", 3);
        daDung(userId, today.minusDays(30), "CHAT", 9);
        daDung(user(), today, "CHAT", 40);

        var body = usage();

        assertThat(body.path("quotas").get(0).path("used").asInt()).isEqualTo(5);
        assertThat(body.path("days").get(29).path("chat").asInt()).isEqualTo(5);
        assertThat(body.path("days").get(29).path("wiki").asInt()).isEqualTo(2);
        assertThat(body.path("days").get(0).path("summary").asInt()).isEqualTo(3);
        assertThat(body.path("days").findValues("chat").stream().mapToInt(JsonNode::asInt).sum()).isEqualTo(5);
    }

    @Test
    void tokenGomTheoNgayGioVietNam() throws Exception {
        var midnight = today.atStartOfDay().minusHours(7); // 00:00 giờ Việt Nam tính bằng UTC
        log(userId, midnight, "CHAT", 100, 20);
        log(userId, midnight, "SUMMARY", 7, null);
        log(userId, midnight, "EMBEDDING", null, null);
        log(userId, midnight.minusSeconds(1), "CHAT", 1000, 0);
        log(userId, midnight.minusDays(29), "CHAT", 3, 0);
        log(userId, midnight.minusDays(29).minusSeconds(1), "CHAT", 50_000, 0);
        log(user(), midnight, "CHAT", 9_999, 0);

        var days = usage().path("days");

        assertThat(days.get(29).path("tokens").asLong()).isEqualTo(127);
        assertThat(days.get(28).path("tokens").asLong()).isEqualTo(1000);
        assertThat(days.get(0).path("tokens").asLong()).isEqualTo(3);
        assertThat(days.findValues("tokens").stream().mapToLong(JsonNode::asLong).sum()).isEqualTo(1130);
    }

    /** Bản ghi do ứng dụng ghi (qua JPA, UTC) phải rơi vào đúng hôm nay dù máy chủ ở múi giờ nào. */
    @Test
    void banGhiCuaUngDungNamTrongHomNay() throws Exception {
        var entry = new AiUsageLog();
        entry.setUser(users.getReferenceById(userId));
        entry.setOperation(AiOperation.CHAT);
        entry.setModel("m");
        entry.setInputTokens(11);
        entry.setOutputTokens(4);
        entry.setStatus(AiStatus.SUCCESS);
        logs.saveAndFlush(entry);

        var saved = jdbc.queryForObject("select created_at from ai_usage_logs where user_id = ?", LocalDateTime.class,
                userId);
        assertThat(saved).isCloseTo(LocalDateTime.now(ZoneOffset.UTC), within(5, ChronoUnit.MINUTES));
        assertThat(usage().path("days").get(29).path("tokens").asLong()).isEqualTo(15);
    }
}
