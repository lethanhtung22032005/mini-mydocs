package com.minimydocs.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình kết nối Gemini. Key chỉ lấy từ biến môi trường GEMINI_API_KEY; không in ra log.
 *
 * @param baseUrl để trống là máy chủ của Google; test trỏ về máy chủ giả
 */
@ConfigurationProperties("app.ai")
public record AiSettings(String apiKey, Duration timeout, String baseUrl) {

    /** Có key thì các chức năng AI mới được gọi (NFR-REL-01). */
    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String toString() {
        return "AiSettings[available=" + available() + "]"; // không lộ key
    }
}
