package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Gemini giả trả SSE chậm: chữ phải đến dần và đóng sớm thì kết nối phải đứt thật. */
class GeminiChatStreamTest {

    private static final int CHUNKS = 40;
    private static final int GAP_MILLIS = 200;

    final CountDownLatch brokenPipe = new CountDownLatch(1);
    volatile int sent;
    volatile String request;
    HttpServer server;

    private GeminiChatStream stream() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            request = exchange.getRequestURI() + " "
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (var out = exchange.getResponseBody()) {
                for (int i = 1; i <= CHUNKS; i++) {
                    var finish = i == CHUNKS ? ",\"finishReason\":\"STOP\"" : "";
                    out.write(("data: {\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"p" + i
                            + " \"}]}" + finish + "}],\"modelVersion\":\"m\",\"usageMetadata\":{\"promptTokenCount\":3,"
                            + "\"candidatesTokenCount\":" + i + "}}\n\n").getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    sent = i;
                    Thread.sleep(GAP_MILLIS);
                }
            } catch (IOException e) {
                brokenPipe.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        var settings = new AiSettings("khoa-gia", Duration.ofSeconds(30),
                "http://127.0.0.1:" + server.getAddress().getPort());
        return new GeminiChatStream(new AiConfig().googleGenAiClient(settings), "gemini-x", 0.2f);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void chuDenDanVaDongSomThiNgatKetNoi() throws Exception {
        try (var response = stream().open("quy tắc", "câu hỏi")) {
            var first = response.iterator().next();

            assertThat(first.text()).isEqualTo("p1 ");
            assertThat(first.promptTokens()).isEqualTo(3);
            assertThat(first.finishReason()).isNull();
            assertThat(sent).as("đoạn đầu đến trước khi máy chủ gửi xong").isLessThan(CHUNKS / 2);
        }

        assertThat(brokenPipe.await(5, TimeUnit.SECONDS)).as("máy chủ thấy kết nối đã đóng").isTrue();
        assertThat(sent).isLessThan(CHUNKS);
        assertThat(request).contains("models/gemini-x:streamGenerateContent", "quy tắc", "câu hỏi", "0.2");
    }

    @Test
    void docHetThiDoanCuoiCoLyDoKetThuc() throws Exception {
        var last = new ChatStream.Chunk(null, null, null, null);
        int count = 0;
        try (var response = stream().open("s", "u")) {
            for (var chunk : response) {
                last = chunk;
                count++;
            }
        }

        assertThat(count).isEqualTo(CHUNKS);
        assertThat(last.finishReason()).isEqualTo("STOP");
        assertThat(last.completionTokens()).isEqualTo(CHUNKS);
    }
}
