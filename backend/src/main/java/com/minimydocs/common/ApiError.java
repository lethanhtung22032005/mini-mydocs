package com.minimydocs.common;

import java.time.Instant;
import java.util.Map;

/** Định dạng lỗi chung của API (SRS 6.2). */
public record ApiError(String code, String message, Map<String, ?> details, Instant timestamp) {

    static ApiError of(ErrorCode code, Map<String, ?> details) {
        return new ApiError(code.name(), code.getMessage(), details, Instant.now());
    }
}
