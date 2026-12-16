package com.minimydocs.ai;

import com.google.genai.errors.ApiException;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/** Ghi ai_usage_logs (FR-SUM-07): chỉ số liệu và mã lỗi, không có nội dung. Ghi lỗi không được làm hỏng việc chính. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiUsageRecorder {
    private static final int MAX_CODE_LENGTH = 40;

    private final AiUsageLogRepository logs;
    private final UserRepository users;
    private final DocumentRepository documents;

    /**
     * @param startNanos System.nanoTime() lúc bắt đầu gọi
     * @param errorCode null là thành công
     */
    public void record(AiOperation operation, String model, Integer inputTokens, Integer outputTokens,
            long startNanos, String errorCode) {
        var scope = AiUsage.current();
        if (scope == null) return;
        var entry = new AiUsageLog();
        entry.setOperation(operation);
        entry.setModel(model);
        entry.setInputTokens(inputTokens);
        entry.setOutputTokens(outputTokens);
        entry.setLatencyMs((int) Duration.ofNanos(System.nanoTime() - startNanos).toMillis());
        entry.setStatus(errorCode == null ? AiStatus.SUCCESS : AiStatus.ERROR);
        entry.setErrorCode(errorCode);
        try {
            entry.setUser(users.getReferenceById(scope.userId()));
            save(entry, scope.documentId());
        } catch (RuntimeException e) {
            log.warn("Không ghi được log sử dụng AI: {}", e.getClass().getName());
        }
    }

    private void save(AiUsageLog entry, Long documentId) {
        if (documentId != null) {
            try {
                entry.setDocument(documents.getReferenceById(documentId));
                logs.saveAndFlush(entry);
                return;
            } catch (DataIntegrityViolationException e) {
                entry.setDocument(null); // tài liệu vừa bị xóa: vẫn giữ số liệu
            }
        }
        logs.saveAndFlush(entry);
    }

    /** Mã ngắn cho cột error_code: mã HTTP của Gemini nếu có, không thì tên loại lỗi. */
    static String errorCode(Throwable error) {
        for (var cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException api) return "HTTP_" + api.code();
        }
        var name = error.getClass().getSimpleName();
        return name.substring(0, Math.min(name.length(), MAX_CODE_LENGTH));
    }
}
