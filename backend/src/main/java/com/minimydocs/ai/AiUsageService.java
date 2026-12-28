package com.minimydocs.ai;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thống kê sử dụng AI của một người dùng (FR-PRF-05, FR-DSH-06). Số lượt lấy từ ai_daily_usage nên khớp với hạn mức;
 * token lấy từ ai_usage_logs, chỉ là ước tính vì Gemini không báo token của embedding. Ngày tính theo giờ Việt Nam.
 */
@Service
@RequiredArgsConstructor
class AiUsageService {
    private static final int DAYS = 30;

    record Quota(AiOperation operation, int used, int limit) {}

    record Day(LocalDate date, int chat, int summary, int wiki, long tokens) {}

    record Usage(List<Quota> quotas, Instant resetAt, List<Day> days) {}

    private final AiQuota quota;
    private final JdbcTemplate jdbc;

    /** {@code days} đủ 30 ngày kể cả hôm nay, cũ trước mới sau; ngày không dùng là 0. */
    @Transactional(readOnly = true)
    public Usage show(long userId) {
        var today = AiQuota.today(Instant.now());
        var from = today.minusDays(DAYS - 1);
        var turns = new HashMap<LocalDate, Map<String, Integer>>();
        jdbc.query("select usage_date, operation, used from ai_daily_usage where user_id = ? and usage_date >= ?",
                row -> {
                    turns.computeIfAbsent(row.getObject("usage_date", LocalDate.class), d -> new HashMap<>())
                            .put(row.getString("operation"), row.getInt("used"));
                }, userId, from);
        // created_at lưu giờ UTC: truyền LocalDateTime để driver không tự đổi múi giờ
        var since = LocalDateTime.ofInstant(from.atStartOfDay(AiQuota.ZONE).toInstant(), ZoneOffset.UTC);
        var tokens = new HashMap<LocalDate, Long>();
        jdbc.query("""
                select date(created_at + interval 7 hour) as day,
                       sum(coalesce(input_tokens, 0) + coalesce(output_tokens, 0)) as tokens
                from ai_usage_logs where user_id = ? and created_at >= ? group by day""",
                row -> {
                    tokens.put(row.getObject("day", LocalDate.class), row.getLong("tokens"));
                }, userId, since);

        var todayTurns = turns.getOrDefault(today, Map.of());
        var quotas = Stream.of(AiOperation.CHAT, AiOperation.SUMMARY, AiOperation.WIKI)
                .map(o -> new Quota(o, todayTurns.getOrDefault(o.name(), 0), quota.limit(o)))
                .toList();
        var days = from.datesUntil(today.plusDays(1)).map(d -> {
            var used = turns.getOrDefault(d, Map.of());
            return new Day(d, used.getOrDefault("CHAT", 0), used.getOrDefault("SUMMARY", 0),
                    used.getOrDefault("WIKI", 0), tokens.getOrDefault(d, 0L));
        }).toList();
        return new Usage(quotas, AiQuota.resetAt(today), days);
    }
}
