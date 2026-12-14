package com.minimydocs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

// Loại cấu hình user mặc định của Spring (mật khẩu ngẫu nhiên in ra log)
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class MiniMyDocsApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniMyDocsApplication.class, args);
    }
}
