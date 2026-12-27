package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Hạn mức AI theo người dùng mỗi ngày (FR-CHAT-13, AS-10, BR-10). */
@SpringBootTest
class AiQuotaTest extends MySqlTest {
    @Autowired AiQuota quota;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;

    long userId;

    @BeforeEach
    void nguoiDungMoi() {
        userId = user();
    }

    private long user() {
        var user = new User();
        user.setEmail("h" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com");
        user.setFullName("An");
        user.setPasswordHash("x");
        return users.save(user).getId();
    }

    private void daDung(AiOperation operation, int used) {
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, ?, ?)",
                userId, AiQuota.today(Instant.now()), operation.name(), used);
    }

    @Test
    void hanMucMacDinhTheoSrs() {
        assertThat(quota.remaining(userId, AiOperation.CHAT)).isEqualTo(50);
        assertThat(quota.remaining(userId, AiOperation.SUMMARY)).isEqualTo(20);
        assertThat(quota.remaining(userId, AiOperation.WIKI)).isEqualTo(20);
    }

    @Test
    void dungHetThiBaoLoiKemHanMucVaThoiDiemReset() {
        daDung(AiOperation.CHAT, 49);
        quota.reserve(userId, AiOperation.CHAT);

        var error = catchThrowableOfType(ApiException.class, () -> quota.reserve(userId, AiOperation.CHAT));

        assertThat(error.getCode()).isEqualTo(ErrorCode.AI_QUOTA_EXCEEDED);
        assertThat(error.getDetails()).containsEntry("limit", 50)
                .containsEntry("resetAt", AiQuota.resetAt(AiQuota.today(Instant.now())));
        assertThat(quota.remaining(userId, AiOperation.CHAT)).isZero();
    }

    @Test
    void moiLoaiVaMoiNguoiTinhRieng() {
        daDung(AiOperation.CHAT, 50);

        assertThat(quota.remaining(userId, AiOperation.SUMMARY)).isEqualTo(20);
        assertThat(quota.remaining(user(), AiOperation.CHAT)).isEqualTo(50);
    }

    @Test
    void sangNgayMoiThiCoLaiDuLuot() {
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, 'CHAT', 50)",
                userId, AiQuota.today(Instant.now()).minusDays(1));

        quota.reserve(userId, AiOperation.CHAT);

        assertThat(quota.remaining(userId, AiOperation.CHAT)).isEqualTo(49);
    }

    @Test
    void hoanLuotVaoDungNgayDaTru() {
        var ticket = quota.reserve(userId, AiOperation.CHAT);
        quota.reserve(userId, AiOperation.CHAT);

        quota.refund(ticket);

        assertThat(quota.remaining(userId, AiOperation.CHAT)).isEqualTo(49);
    }

    @Test
    void ngayTinhTheoGioVietNam() {
        assertThat(AiQuota.today(Instant.parse("2026-12-27T16:59:59Z"))).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(AiQuota.today(Instant.parse("2026-12-27T17:00:00Z"))).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(AiQuota.resetAt(LocalDate.of(2026, 12, 27))).isEqualTo(Instant.parse("2026-12-27T17:00:00Z"));
    }

    @Test
    void goiSongSongKhongVuotHanMuc() throws Exception {
        daDung(AiOperation.SUMMARY, 15);
        Callable<Boolean> call = () -> {
            try {
                quota.reserve(userId, AiOperation.SUMMARY);
                return true;
            } catch (ApiException e) {
                return false;
            }
        };
        int accepted = 0;
        try (var pool = Executors.newFixedThreadPool(8)) {
            var calls = new ArrayList<Callable<Boolean>>();
            for (int i = 0; i < 16; i++) calls.add(call);
            for (var result : pool.invokeAll(calls)) if (result.get()) accepted++;
        }
        assertThat(accepted).isEqualTo(5);
        assertThat(quota.remaining(userId, AiOperation.SUMMARY)).isZero();
    }

    @Test
    void lanDauTrongNgayGoiSongSongVanDemDu() throws Exception {
        try (var pool = Executors.newFixedThreadPool(8)) {
            var calls = new ArrayList<Callable<Object>>();
            for (int i = 0; i < 8; i++) calls.add(() -> quota.reserve(userId, AiOperation.CHAT));
            for (var result : pool.invokeAll(calls)) result.get();
        }
        assertThat(quota.remaining(userId, AiOperation.CHAT)).isEqualTo(42);
    }

    @Test
    void hoanLuotCuaHomQuaKhongCongVaoHomNay() {
        var yesterday = AiQuota.today(Instant.now()).minusDays(1);
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, 'CHAT', 3)",
                userId, yesterday);
        daDung(AiOperation.CHAT, 5);

        quota.refund(new AiQuota.Ticket(userId, AiOperation.CHAT, yesterday));

        assertThat(quota.remaining(userId, AiOperation.CHAT)).isEqualTo(45);
        assertThat(jdbc.queryForObject("select used from ai_daily_usage where user_id = ? and usage_date = ?",
                Integer.class, userId, yesterday)).isEqualTo(2);
    }
}
