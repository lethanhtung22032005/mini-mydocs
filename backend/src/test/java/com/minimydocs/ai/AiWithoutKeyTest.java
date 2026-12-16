package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.minimydocs.MySqlTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** NFR-REL-01: không có key ứng dụng vẫn khởi động, AI báo không khả dụng. */
@SpringBootTest
class AiWithoutKeyTest extends MySqlTest {

    @Autowired AiSettings settings;

    @Test
    void khoiDongDuocVaBaoKhongKhaDung() {
        assertThat(settings.available()).isFalse();
    }
}
