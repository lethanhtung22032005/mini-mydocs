package com.minimydocs.chat;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class ChatController {
    private static final Duration STREAM_TIMEOUT = Duration.ofMinutes(3);
    private final ChatService chat;

    @GetMapping("/documents/{id}/chat")
    ChatDtos.ChatResponse open(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return chat.open(Long.parseLong(jwt.getSubject()), id);
    }

    @PostMapping("/chat/sessions/{sid}/messages")
    ChatDtos.Message ask(@AuthenticationPrincipal Jwt jwt, @PathVariable long sid,
            @Valid @RequestBody ChatDtos.AskRequest request) {
        return chat.ask(Long.parseLong(jwt.getSubject()), sid, request.question());
    }

    /**
     * Sự kiện: {@code delta} {text} nhiều lần, rồi {@code done} (câu trả lời cuối kèm nguồn, thay cho phần đã
     * nhận) hoặc {@code error} {code, message}. Lỗi quyền và dữ liệu trả JSON thường trước khi mở dòng.
     */
    @PostMapping("/chat/sessions/{sid}/messages/stream")
    SseEmitter askStream(@AuthenticationPrincipal Jwt jwt, @PathVariable long sid,
            @Valid @RequestBody ChatDtos.AskRequest request, HttpServletResponse response) {
        var emitter = new SseEmitter(STREAM_TIMEOUT.toMillis());
        var work = chat.askStream(Long.parseLong(jwt.getSubject()), sid, request.question(),
                text -> send(emitter, "delta", Map.of("text", text)));
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no"); // nginx không gom lại
        Thread.ofVirtual().name("chat-stream").start(() -> run(emitter, work));
        return emitter;
    }

    private static void run(SseEmitter emitter, Supplier<ChatDtos.Message> work) {
        try {
            try {
                send(emitter, "done", work.get());
            } catch (ApiException e) {
                sendError(emitter, e.getCode());
            } catch (UncheckedIOException e) {
                throw e;
            } catch (RuntimeException e) {
                log.error("Lỗi khi trả lời dạng dòng", e);
                sendError(emitter, ErrorCode.INTERNAL_ERROR);
            }
            emitter.complete();
        } catch (UncheckedIOException e) {
            emitter.completeWithError(e); // người dùng đã dừng hoặc mất kết nối
        }
    }

    private static void sendError(SseEmitter emitter, ErrorCode code) {
        send(emitter, "error", Map.of("code", code.name(), "message", code.getMessage()));
    }

    private static void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (IllegalStateException e) { // đã hết giờ hoặc đã đóng
            throw new UncheckedIOException(new IOException(e));
        }
    }
}
