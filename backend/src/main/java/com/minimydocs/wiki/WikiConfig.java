package com.minimydocs.wiki;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class WikiConfig {
    /** Pool riêng cho cập nhật wiki, để không tranh luồng với xử lý PDF; người dùng khác xếp hàng chờ. */
    @Bean
    ThreadPoolTaskExecutor wikiExecutor(@Value("${app.wiki.threads:1}") int threads) {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setThreadNamePrefix("wiki-");
        return executor;
    }
}
