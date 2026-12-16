package com.minimydocs.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Sinh vector theo lô (tối đa 100 đoạn mỗi lần gọi, FR-RET-01). Thử lại đã làm ở thư viện Gemini. */
@Slf4j
@Service
public class EmbeddingService {
    private static final int BATCH_SIZE = 100;

    private final EmbeddingModel model;
    private final AiSettings settings;
    private final String modelName;

    public EmbeddingService(EmbeddingModel model, AiSettings settings,
            @Value("${spring.ai.google.genai.embedding.text.options.model}") String modelName) {
        this.model = model;
        this.settings = settings;
        this.modelName = modelName;
    }

    /**
     * @param keepGoing hỏi trước mỗi lô; false (tài liệu đã bị xóa) thì dừng và trả null
     * @return vector theo đúng thứ tự của texts
     * @throws AiUnavailableException không có key, gọi lỗi hoặc trả thiếu vector
     */
    public List<float[]> embed(List<String> texts, BooleanSupplier keepGoing) {
        if (!settings.available()) {
            throw new AiUnavailableException("Chưa cấu hình GEMINI_API_KEY");
        }
        var vectors = new ArrayList<float[]>(texts.size());
        for (int from = 0; from < texts.size(); from += BATCH_SIZE) {
            if (!keepGoing.getAsBoolean()) return null;
            var batch = texts.subList(from, Math.min(from + BATCH_SIZE, texts.size()));
            vectors.addAll(call(batch));
        }
        return vectors;
    }

    private List<float[]> call(List<String> batch) {
        List<float[]> result;
        try {
            result = model.embed(batch);
        } catch (RuntimeException e) {
            // chỉ ghi loại lỗi: thông báo của thư viện có thể kèm nội dung gửi đi
            log.warn("Gọi embedding lỗi: {}", e.getClass().getName());
            throw new AiUnavailableException("Gọi embedding lỗi");
        }
        if (result.size() != batch.size() || result.stream().anyMatch(v -> v == null || v.length == 0)) {
            throw new AiUnavailableException("Gemini trả thiếu vector");
        }
        return result;
    }

    /** Tên model lưu kèm vector để không trộn vector của hai model (DR-07). */
    public String model() {
        return modelName;
    }
}
