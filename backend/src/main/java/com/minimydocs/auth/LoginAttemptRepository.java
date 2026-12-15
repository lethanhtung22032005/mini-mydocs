package com.minimydocs.auth;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, String> {

    /**
     * Đếm thêm một lần thử bằng một câu lệnh nguyên tử; lần thứ 5 đặt luôn thời điểm hết khóa, khóa đã hết hạn
     * thì đếm lại từ 1. MySQL gán từ trái sang phải: locked_until thấy failed_count mới.
     */
    @Modifying
    @Query(value = """
            INSERT INTO login_attempts (email, failed_count) VALUES (:email, 1)
            ON DUPLICATE KEY UPDATE
              failed_count = IF(locked_until <= :now, 1, failed_count + 1),
              locked_until = IF(locked_until <= :now, NULL,
                                IF(failed_count >= 5 AND locked_until IS NULL, :until, locked_until))
            """, nativeQuery = true)
    void countAttempt(@Param("email") String email, @Param("now") Instant now, @Param("until") Instant until);

    @Query("select a.failedCount from LoginAttempt a where a.email = :email")
    int failedCount(@Param("email") String email);

    @Modifying
    @Query("delete from LoginAttempt a where a.email = :email")
    void clear(@Param("email") String email);
}
