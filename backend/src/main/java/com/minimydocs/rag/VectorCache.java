package com.minimydocs.rag;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.minimydocs.document.ChunkVector;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.VectorStamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Vector của từng tài liệu trong bộ nhớ (T077), giới hạn theo dung lượng. Khóa gồm dấu phiên bản đọc từ CSDL ở mỗi
 * câu hỏi, nên xử lý lại, đổi model hay xóa tài liệu không cần báo cho cache: khóa cũ không được hỏi tới nữa và tự
 * bị đẩy ra. Quyền sở hữu do truy vấn lấy dấu phiên bản kiểm tra, cache không tự trả lời câu hỏi "của ai".
 */
@Component
class VectorCache {
    private record Key(VectorStamp stamp, String model) {}

    /** Vector đã đưa về độ dài 1, nên cosine chỉ còn là tích vô hướng. */
    record Vectors(long documentId, long[] chunkIds, float[][] units) {
        int bytes() {
            int total = 64;
            for (var unit : units) total += 32 + unit.length * Float.BYTES;
            return total;
        }
    }

    private final DocumentChunkRepository chunks;
    private final int batch;
    private final Cache<Key, Vectors> cache;

    VectorCache(DocumentChunkRepository chunks, @Value("${app.rag.scan-batch:1000}") int batch,
            @Value("${app.rag.vector-cache-mb:64}") long megabytes) {
        this.chunks = chunks;
        this.batch = batch;
        this.cache = Caffeine.newBuilder()
                .maximumWeight(megabytes * 1024 * 1024)
                .weigher((Key key, Vectors vectors) -> vectors.bytes())
                .expireAfterAccess(Duration.ofMinutes(30))
                .build();
    }

    /**
     * Đưa lần lượt vector của từng tài liệu cho {@code use}. Phần chưa có trong cache đọc theo nhóm tài liệu: đủ
     * {@code scan-batch} đoạn thì đọc, nên thư viện lớn hơn cache không phải nằm trọn trong bộ nhớ. Một tài liệu luôn
     * đọc trọn, và nhóm đang đọc không tính vào giới hạn của cache.
     */
    void forEach(long userId, List<VectorStamp> stamps, String model, Consumer<Vectors> use) {
        var missing = new ArrayList<VectorStamp>();
        long pending = 0;
        for (var stamp : stamps) {
            var cached = cache.getIfPresent(new Key(stamp, model));
            if (cached != null) {
                use.accept(cached);
                continue;
            }
            missing.add(stamp);
            pending += stamp.chunks();
            if (pending >= batch) {
                load(userId, missing, model, use);
                missing.clear();
                pending = 0;
            }
        }
        if (!missing.isEmpty()) load(userId, missing, model, use);
    }

    private void load(long userId, List<VectorStamp> stamps, String model, Consumer<Vectors> use) {
        var byDocument = chunks.findVectors(stamps.stream().map(VectorStamp::documentId).toList(), userId, model)
                .stream().collect(Collectors.groupingBy(ChunkVector::documentId));
        for (var stamp : stamps) {
            var rows = byDocument.getOrDefault(stamp.documentId(), List.of());
            var vectors = new Vectors(stamp.documentId(), rows.stream().mapToLong(ChunkVector::chunkId).toArray(),
                    rows.stream().map(r -> unit(r.embedding())).toArray(float[][]::new));
            cache.put(new Key(stamp, model), vectors);
            use.accept(vectors);
        }
    }

    /** Vector toàn số 0 giữ nguyên: tích vô hướng bằng 0, tức là không liên quan. */
    static float[] unit(float[] vector) {
        double sum = 0;
        for (float x : vector) sum += (double) x * x;
        if (sum == 0) return vector;
        double length = Math.sqrt(sum);
        var unit = new float[vector.length];
        for (int i = 0; i < unit.length; i++) unit[i] = (float) (vector[i] / length);
        return unit;
    }
}
