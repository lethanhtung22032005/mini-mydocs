package com.minimydocs.ai;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.ai.google.genai.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Tự tạo client Gemini thay cho autoconfiguration của Spring AI: thiếu key thì bản tự động chuyển sang Vertex AI và
 * làm ứng dụng không khởi động được; ở đây còn đặt được timeout.
 */
@Configuration
@EnableConfigurationProperties(AiSettings.class)
class AiConfig {
    /** Giá trị giữ chỗ để tạo được client khi chưa có key; nơi gọi AI phải kiểm tra AiSettings.available() trước. */
    private static final String NO_KEY = "chua-cau-hinh";
    private static final int MAX_ATTEMPTS = 3;

    @Bean
    Client googleGenAiClient(AiSettings settings) {
        // Thử lại ở tầng thư viện Gemini (408/429/5xx): spring.ai.retry không nhận ra ngoại lệ của thư viện này
        var http = HttpOptions.builder()
                .timeout((int) settings.timeout().toMillis())
                .retryOptions(HttpRetryOptions.builder().attempts(MAX_ATTEMPTS).build());
        if (StringUtils.hasText(settings.baseUrl())) {
            http.baseUrl(settings.baseUrl());
        }
        return Client.builder()
                .apiKey(settings.available() ? settings.apiKey() : NO_KEY)
                .vertexAI(false)
                .httpOptions(http.build())
                .build();
    }

    @Bean
    GoogleGenAiEmbeddingConnectionDetails googleGenAiEmbeddingConnectionDetails(AiSettings settings, Client client) {
        return GoogleGenAiEmbeddingConnectionDetails.builder()
                .apiKey(settings.available() ? settings.apiKey() : NO_KEY)
                .genAiClient(client)
                .build();
    }
}
