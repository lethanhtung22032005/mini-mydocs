package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minimydocs.MySqlTest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Gemini giả trên máy: kiểm tra model, số chiều, key và timeout được đưa đúng vào request. */
@SpringBootTest(properties = {"app.ai.api-key=khoa-gia", "app.ai.timeout=2s", "spring.ai.retry.max-attempts=1"})
class AiConfigTest extends MySqlTest {

    static final List<String> REQUESTS = new CopyOnWriteArrayList<>();
    static volatile long delayMillis;
    static final HttpServer SERVER = server();

    static HttpServer server() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/", exchange -> {
                var path = exchange.getRequestURI().getPath();
                REQUESTS.add(path + " key=" + exchange.getRequestHeaders().getFirst("x-goog-api-key") + " "
                        + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                var body = (path.contains("generateContent")
                        ? "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"chao\"}]},"
                                + "\"finishReason\":\"STOP\"}],\"responseId\":\"r1\",\"modelVersion\":\"gemini-3.8-flash\",\"usageMetadata\":{\"promptTokenCount\":1,"
                                + "\"candidatesTokenCount\":1,\"totalTokenCount\":2}}"
                        : "{\"embeddings\":[{\"values\":[0.5,0.25]}]}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void baseUrl(DynamicPropertyRegistry registry) {
        registry.add("app.ai.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Autowired ChatModel chat;
    @Autowired EmbeddingModel embedding;
    @Autowired AiSettings settings;

    @Test
    void goiDungModelSoChieuVaKey() {
        REQUESTS.clear();
        delayMillis = 0;

        assertThat(chat.call("xin chao")).isEqualTo("chao");
        assertThat(embedding.embed("xin chao")).containsExactly(0.5f, 0.25f);

        assertThat(settings.available()).isTrue();
        assertThat(REQUESTS).hasSize(2);
        assertThat(REQUESTS.get(0)).contains("models/gemini-3.8-flash:generateContent", "key=khoa-gia");
        assertThat(REQUESTS.get(1)).contains("models/gemini-embedding-001", "key=khoa-gia", "768");
    }

    @Test
    void quaThoiGianChoThiBaoLoiChuKhongTreo() {
        delayMillis = 6000;
        long start = System.currentTimeMillis();

        assertThatThrownBy(() -> embedding.embed("cham")).isInstanceOf(RuntimeException.class);

        assertThat(System.currentTimeMillis() - start).isLessThan(5000);
        delayMillis = 0;
    }
}
