package com.minimydocs.ai;

import com.google.genai.errors.ApiException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Sinh vector theo lô (tối đa 100 đoạn mỗi lần gọi, FR-RET-01). Lỗi tạm thời ngắn do thư viện Gemini thử lại; hết hạn mức thì chờ ở đây. */
@Slf4j
@Service
public class EmbeddingService {
    private static final int BATCH_SIZE = 100;
    private static final int BATCH_CHARS = 60_000;
    private static final int MAX_RATE_LIMIT_WAITS = 5;

    private final EmbeddingModel model;
    private final AiUsageRecorder usage;
    private final AiSettings settings;
    private final String modelName;
    private final Duration rateLimitWait;

    public EmbeddingService(EmbeddingModel model, AiSettings settings,
            @Value("${spring.ai.google.genai.embedding.text.options.model}") String modelName,
            @Value("${app.ai.rate-limit-wait:65s}") Duration rateLimitWait, AiUsageRecorder usage) {
        this.usage = usage;
        this.model = model;
        this.settings = settings;
        this.modelName = modelName;
        this.rateLimitWait = rateLimitWait;
    }

    /**
     * @param keepGoing hỏi trước mỗi lần gọi; false (tài liệu đã bị xóa) thì dừng và trả null
     * @return vector theo đúng thứ tự của texts
     * @throws AiUnavailableException không có key, gọi lỗi hoặc trả thiếu vector
     */
    public List<float[]> embed(List<String> texts, BooleanSupplier keepGoing) {
        if (!settings.available()) {
            throw new AiUnavailableException("Chưa cấu hình GEMINI_API_KEY");
        }
        var vectors = new ArrayList<float[]>(texts.size());
        int from = 0;
        int waits = 0;
        while (from < texts.size()) {
            if (!keepGoing.getAsBoolean()) return null;
            var batch = texts.subList(from, batchEnd(texts, from));
            try {
                vectors.addAll(call(batch));
                from += batch.size();
                waits = 0;
            } catch (RateLimitedException e) {
                if (++waits > MAX_RATE_LIMIT_WAITS) {
                    throw new AiUnavailableException("Hết hạn mức gọi embedding");
                }
                pause();
            }
        }
        return vectors;
    }

    /** Lô tối đa 100 đoạn và khoảng 15.000 token, để không một lần gọi nào ngốn hết hạn mức mỗi phút. */
    private static int batchEnd(List<String> texts, int from) {
        int end = from;
        int chars = 0;
        while (end < texts.size() && end - from < BATCH_SIZE) {
            chars += texts.get(end).length();
            if (chars > BATCH_CHARS && end > from) break;
            end++;
        }
        return end;
    }

    private List<float[]> call(List<String> batch) {
        List<float[]> result;
        var start = System.nanoTime();
        try {
            result = model.embed(batch);
        } catch (RuntimeException e) {
            record(start, AiUsageRecorder.errorCode(e));
            if (isRateLimit(e)) throw new RateLimitedException();
            // chỉ ghi loại lỗi: thông báo của thư viện có thể kèm nội dung gửi đi
            log.warn("Gọi embedding lỗi: {}", e.getClass().getName());
            throw new AiUnavailableException("Gọi embedding lỗi");
        }
        if (result.size() != batch.size() || result.stream().anyMatch(v -> v == null || v.length == 0)) {
            record(start, "INVALID_OUTPUT");
            throw new AiUnavailableException("Gemini trả thiếu vector");
        }
        record(start, null);
        return result;
    }

    /** Spring AI không trả số token cho embedding nên để trống. */
    private void record(long start, String errorCode) {
        usage.record(AiOperation.EMBEDDING, modelName, null, null, start, errorCode);
    }

    private static boolean isRateLimit(Throwable error) {
        for (var cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException api && api.code() == 429) return true;
        }
        return false;
    }

    /** Hạn mức của Gemini tính theo phút: thư viện chỉ chờ vài giây nên phải chờ thêm ở đây. */
    private void pause() {
        log.warn("Gemini báo hết hạn mức, chờ {} giây", rateLimitWait.toSeconds());
        try {
            Thread.sleep(rateLimitWait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("Bị ngắt khi chờ hạn mức");
        }
    }

    private static class RateLimitedException extends RuntimeException {}

    /**
     * Vector của câu hỏi, cùng model với tài liệu (FR-RET-02). Không chờ khi hết hạn mức vì người dùng đang đợi.
     * Spring AI 1.1.8 không gửi taskType nên cả hai phía đều không đặt.
     */
    public float[] embedQuery(String question) {
        if (!settings.available()) {
            throw new AiUnavailableException("Chưa cấu hình GEMINI_API_KEY");
        }
        try {
            return call(List.of(question)).getFirst();
        } catch (RateLimitedException e) {
            throw new AiUnavailableException("Hết hạn mức gọi embedding");
        }
    }

    /** Tên model lưu kèm vector để không trộn vector của hai model (DR-07). */
    public String model() {
        return modelName;
    }
}
