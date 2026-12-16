package com.minimydocs.common;

import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cấu hình Tomcat cho upload. */
@Configuration
public class UploadConfig {

    /** Header của từng part (có tên file UTF-8) mặc định chỉ 512 byte: tên tiếng Việt ~150 ký tự đã bị báo nhầm là quá 20 MB. */
    private static final int MAX_PART_HEADER_BYTES = 8 * 1024;

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> partHeaderLimit() {
        return factory -> factory.addConnectorCustomizers(connector -> connector.setMaxPartHeaderSize(MAX_PART_HEADER_BYTES));
    }
}
