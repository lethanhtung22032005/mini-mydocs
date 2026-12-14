package com.minimydocs.ai;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, Long> {
    long countByUserIdAndOperationAndCreatedAtAfter(Long userId, AiOperation operation, Instant after);
}
