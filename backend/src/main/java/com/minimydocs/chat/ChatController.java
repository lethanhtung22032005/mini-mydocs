package com.minimydocs.chat;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class ChatController {
    private static final Duration STREAM_TIMEOUT = Duration.ofMinutes(3);
    private static final Duration HEARTBEAT = Duration.ofSeconds(1);
    private final ChatService chat;

    @GetMapping("/documents/{id}/chat")
    ChatDtos.ChatResponse open(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return chat.open(Long.parseLong(jwt.getSubject()), id);
    }

    @GetMapping("/chat/sessions")
    List<ChatDtos.SessionInfo> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long documentId) {
        return chat.list(Long.parseLong(jwt.getSubject()), documentId);
    }

    @PostMapping("/documents/{id}/chat/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    ChatDtos.ChatResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return chat.create(Long.parseLong(jwt.getSubject()), id);
    }

    /** Phiên trên nhiều tài liệu hoặc một danh mục (FR-CHAT-11). */
    @PostMapping("/chat/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    ChatDtos.ChatResponse createScoped(@AuthenticationPrincipal Jwt jwt, @RequestBody ChatDtos.ScopeRequest request) {
        return chat.createScoped(Long.parseLong(jwt.getSubject()), request);
    }

    @GetMapping("/chat/sessions/{sid}")
    ChatDtos.ChatResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long sid) {
        return chat.get(Long.parseLong(jwt.getSubject()), sid);
    }

    @PatchMapping("/chat/sessions/{sid}")
    ChatDtos.SessionInfo rename(@AuthenticationPrincipal Jwt jwt, @PathVariable long sid,
            @Valid @RequestBody ChatDtos.RenameRequest request) {
        return chat.rename(Long.parseLong(jwt.getSubject()), sid, request.title());
    }

    @DeleteMapping("/chat/sessions/{sid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long sid) {
        chat.delete(Long.parseLong(jwt.getSubject()), sid);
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
        var gone = new AtomicBoolean();
        emitter.onError(e -> gone.set(true));
        emitter.onTimeout(() -> gone.set(true));
        var work = chat.askStream(Long.parseLong(jwt.getSubject()), sid, request.question(),
                text -> send(emitter, gone, SseEmitter.event().name("delta")
                        .data(Map.of("text", text), MediaType.APPLICATION_JSON)),
                gone::get);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no"); // nginx không gom lại
        Thread.ofVirtual().name("chat-stream").start(() -> run(emitter, gone, work));
        return emitter;
    }

    private static void run(SseEmitter emitter, AtomicBoolean gone, Supplier<ChatDtos.Message> work) {
        var done = new CountDownLatch(1);
        Thread.ofVirtual().name("chat-heartbeat").start(() -> heartbeat(emitter, gone, done));
        try {
            try {
                sendEvent(emitter, gone, "done", work.get());
            } catch (ApiException e) {
                sendError(emitter, gone, e.getCode());
            } catch (CancellationException e) {
                throw e;
            } catch (RuntimeException e) {
                // chỉ loại lỗi và vị trí: message có thể chứa câu hỏi hay câu trả lời (NFR-SEC-07)
                log.error("Lỗi khi trả lời dạng dòng: {}", GlobalExceptionHandler.describe(e));
                sendError(emitter, gone, ErrorCode.INTERNAL_ERROR);
            }
        } catch (CancellationException e) {
            log.debug("Người dùng đã dừng dòng trả lời");
        } finally {
            done.countDown();
            emitter.complete();
        }
    }

    /**
     * Ghi một dòng chú thích đều đặn: khi Gemini chưa trả chữ nào thì đây là cách duy nhất biết người dùng đã dừng.
     */
    private static void heartbeat(SseEmitter emitter, AtomicBoolean gone, CountDownLatch done) {
        try {
            while (!done.await(HEARTBEAT.toMillis(), TimeUnit.MILLISECONDS)) {
                send(emitter, gone, SseEmitter.event().comment("ping"));
            }
        } catch (CancellationException e) {
            log.debug("Kết nối dòng đã đóng");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void sendError(SseEmitter emitter, AtomicBoolean gone, ErrorCode code) {
        sendEvent(emitter, gone, "error", Map.of("code", code.name(), "message", code.getMessage()));
    }

    private static void sendEvent(SseEmitter emitter, AtomicBoolean gone, String name, Object data) {
        send(emitter, gone, SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
    }

    private static void send(SseEmitter emitter, AtomicBoolean gone, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) { // mất kết nối, hết giờ hoặc đã đóng
            gone.set(true);
            throw new CancellationException("Kết nối đã đóng");
        }
    }
}
