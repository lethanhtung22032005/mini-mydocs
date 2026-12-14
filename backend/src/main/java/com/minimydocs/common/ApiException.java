package com.minimydocs.common;

import java.util.Map;
import lombok.Getter;

/** Lỗi nghiệp vụ; GlobalExceptionHandler đổi thành ApiError. */
@Getter
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final transient Map<String, Object> details;

    public ApiException(ErrorCode code) {
        this(code, null);
    }

    public ApiException(ErrorCode code, Map<String, Object> details) {
        super(code.name());
        this.code = code;
        this.details = details;
    }
}
