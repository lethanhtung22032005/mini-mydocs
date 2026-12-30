package com.minimydocs.ai;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hạn mức AI theo người dùng mỗi ngày (FR-CHAT-13, AS-10), tính lại từ 00:00 giờ Việt Nam (BR-10). Trừ lượt trước khi
 * gọi Gemini để các yêu cầu song song không cùng lọt qua; AI lỗi thì hoàn lại, người dùng tự dừng thì không.
 */
@Service
public class AiQuota {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    /** Một lượt đã trừ; giữ ngày để hoàn đúng chỗ khi lời gọi vắt qua nửa đêm. */
    public record Ticket(long userId, AiOperation operation, LocalDate day) {}

    private final Map<AiOperation, Integer> limits;
    private final UserRepository users;
    private final JdbcTemplate jdbc;

    AiQuota(UserRepository users, JdbcTemplate jdbc, @Value("${app.ai.quota.chat-per-day}") int chat,
            @Value("${app.ai.quota.summary-per-day}") int summary, @Value("${app.ai.quota.wiki-per-day}") int wiki) {
        this.users = users;
        this.jdbc = jdbc;
        this.limits = Map.of(AiOperation.CHAT, chat, AiOperation.SUMMARY, summary, AiOperation.WIKI, wiki);
    }

    /** Trừ một lượt, hết lượt thì ném AI_QUOTA_EXCEEDED kèm {@code limit} và {@code resetAt}. */
    @Transactional
    public Ticket reserve(long userId, AiOperation operation) {
        // khóa dòng người dùng trước như mọi thao tác ghi khác, để đếm và trừ không đua nhau
        users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var day = today(Instant.now());
        if (remaining(userId, operation, day) <= 0) throw exceeded(operation, day);
        jdbc.update("""
                insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, ?, 1)
                on duplicate key update used = used + 1""", userId, day, operation.name());
        return new Ticket(userId, operation, day);
    }

    @Transactional
    public void refund(Ticket ticket) {
        jdbc.update("""
                update ai_daily_usage set used = used - 1
                where user_id = ? and usage_date = ? and operation = ? and used > 0""",
                ticket.userId(), ticket.day(), ticket.operation().name());
    }

    /** Báo lỗi ngay nếu đã hết lượt, không trừ. */
    public void requireAvailable(long userId, AiOperation operation) {
        var day = today(Instant.now());
        if (remaining(userId, operation, day) <= 0) throw exceeded(operation, day);
    }

    int limit(AiOperation operation) {
        return limits.get(operation);
    }

    public int remaining(long userId, AiOperation operation) {
        return remaining(userId, operation, today(Instant.now()));
    }

    private int remaining(long userId, AiOperation operation, LocalDate day) {
        var used = jdbc.queryForObject("""
                select coalesce(sum(used), 0) from ai_daily_usage
                where user_id = ? and usage_date = ? and operation = ?""",
                Integer.class, userId, day, operation.name());
        return Math.max(0, limits.get(operation) - used);
    }

    private ApiException exceeded(AiOperation operation, LocalDate day) {
        return new ApiException(ErrorCode.AI_QUOTA_EXCEEDED,
                Map.of("limit", limits.get(operation), "resetAt", resetAt(day)));
    }

    /** Ngày theo giờ Việt Nam. */
    public static LocalDate today(Instant now) {
        return LocalDate.ofInstant(now, ZONE);
    }

    static Instant resetAt(LocalDate day) {
        return day.plusDays(1).atStartOfDay(ZONE).toInstant();
    }
}
