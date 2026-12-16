package com.minimydocs.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class GlobalExceptionHandlerTest {

    final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void clientNgatGiuaChungThiKhongTraThemGi() {
        var response = new MockHttpServletResponse();
        response.setCommitted(true);

        assertThat(handler.unexpected(new IOException("đã ngắt"), response)).isNull();
    }

    @Test
    void loiKhacVanTra500() {
        var response = new MockHttpServletResponse();

        assertThat(handler.unexpected(new IOException("đĩa hỏng"), response).getStatusCode().value()).isEqualTo(500);
        response.setCommitted(true);
        assertThat(handler.unexpected(new IllegalStateException(), response).getStatusCode().value()).isEqualTo(500);
    }
}
