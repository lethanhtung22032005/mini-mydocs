package com.minimydocs.auth;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Đếm lần thử sai theo khóa (email khi đăng nhập, "pw:{userId}" khi đổi mật khẩu); FR-AUTH-07.
 * Đếm trước khi kiểm tra mật khẩu và commit ngay, nên đoán song song cũng chỉ được 5 lần.
 */
@Service
@RequiredArgsConstructor
class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(15);

    private final LoginAttemptRepository attempts;
    private final TransactionTemplate transaction;

    /** Ghi nhận một lần thử; true nếu khóa này đã vượt 5 lần thử trong thời gian khóa. */
    boolean countAndCheckLocked(String key) {
        var count = transaction.execute(status -> {
            var now = Instant.now();
            attempts.countAttempt(key, now, now.plus(LOCK_TIME));
            return attempts.failedCount(key);
        });
        return count > MAX_ATTEMPTS;
    }

    void clear(String key) {
        transaction.executeWithoutResult(status -> attempts.clear(key));
    }
}
