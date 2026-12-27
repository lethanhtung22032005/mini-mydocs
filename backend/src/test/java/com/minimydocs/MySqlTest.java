package com.minimydocs;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.MySQLContainer;

/** Một MySQL tạm dùng chung cho mọi test, không đụng database trên máy. */
public abstract class MySqlTest {

    @ServiceConnection
    // Mỗi context test được cache giữ một pool Hikari riêng; mặc định 151 kết nối không đủ cho mọi context
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0").withCommand("--max-connections=500");

    static {
        MYSQL.start();
    }
}
