package com.minimydocs.ai;

/** Gemini không dùng được: thiếu key, quá tải, hết hạn mức hoặc trả dữ liệu sai. Không mang nội dung người dùng. */
public class AiUnavailableException extends RuntimeException {
    public AiUnavailableException(String reason) {
        super(reason);
    }
}
