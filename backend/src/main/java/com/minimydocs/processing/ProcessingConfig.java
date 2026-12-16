package com.minimydocs.processing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableScheduling
class ProcessingConfig {

    /** Pool riêng cho xử lý PDF: hàng đợi không giới hạn, tài liệu chờ tới lượt. */
    @Bean
    ThreadPoolTaskExecutor processingExecutor(@Value("${app.processing.threads:2}") int threads) {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setThreadNamePrefix("pdf-");
        return executor;
    }
}
