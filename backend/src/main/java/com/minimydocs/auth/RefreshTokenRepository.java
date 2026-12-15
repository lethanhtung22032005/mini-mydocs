package com.minimydocs.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Trả về 1 nếu chính lời gọi này thu hồi được token, 0 nếu nó đã bị thu hồi. */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.id = :id and t.revokedAt is null")
    int revokeIfActive(@Param("id") Long id, @Param("now") Instant now);

    /** Thu hồi mọi token còn hiệu lực của người dùng, trừ token có hash `keepHash` ("" nếu không giữ token nào). */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now"
            + " where t.user.id = :userId and t.revokedAt is null and t.tokenHash <> :keepHash")
    int revokeAllExcept(@Param("userId") Long userId, @Param("keepHash") String keepHash, @Param("now") Instant now);
}
