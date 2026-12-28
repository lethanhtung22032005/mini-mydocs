package com.minimydocs.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.minimydocs.MySqlTest;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.document.EmbeddingConverter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Đo bước truy xuất (NFR-PERF-03), không tính lời gọi Gemini. Tên không kết thúc bằng Test nên không chạy cùng bộ test:
 * {@code mvn test -Dtest=RetrievalBenchmark}
 */
@SpringBootTest
class RetrievalBenchmark extends MySqlTest {
    private static final int DIMENSIONS = 768;
    private static final int ROUNDS = 40;
    private static final int SYLLABLES = 12 * 12 * 6;

    @Autowired RetrievalService retrieval;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @MockitoBean EmbeddingService embeddings;

    final Random random = new Random(1);

    @Test
    void doThoiGian() {
        when(embeddings.model()).thenReturn("m1");
        var user = user();
        long big = document(user, 900); // 300 trang, 3 đoạn mỗi trang
        for (int i = 0; i < 50; i++) document(user, 200); // cả thư viện 10.900 đoạn
        // vừa chèn hàng loạt nên MySQL còn tưởng bảng rỗng và chọn quét cả bảng; máy thật tự cập nhật thống kê
        jdbc.queryForList("analyze table documents, document_chunks");
        when(embeddings.embedQuery(any())).thenAnswer(call -> vector());

        measure("Một tài liệu 300 trang (900 đoạn)", () -> retrieval.retrieve(user.getId(), big, text(12)));
        measure("Toàn thư viện (10.900 đoạn)", () -> retrieval.searchLibrary(user.getId(), text(12), 10));
    }

    private void measure(String name, Supplier<java.util.List<Match>> call) {
        var millis = new double[ROUNDS];
        for (int i = 0; i < ROUNDS; i++) {
            long start = System.nanoTime();
            assertThat(call.get()).isNotEmpty();
            millis[i] = (System.nanoTime() - start) / 1e6;
        }
        double first = millis[0];
        Arrays.sort(millis);
        System.out.printf("DO %s: lan dau %.0f ms, trung vi %.1f ms, p95 %.1f ms%n",
                name, first, millis[ROUNDS / 2], millis[(int) (ROUNDS * 0.95) - 1]);
    }

    /** Mọi thành phần dương nên các vector gần nhau, luôn vượt ngưỡng: trường hợp nhiều ứng viên nhất. */
    private float[] vector() {
        var v = new float[DIMENSIONS];
        for (int i = 0; i < DIMENSIONS; i++) v[i] = random.nextFloat();
        return v;
    }

    /** Tiếng có tần suất lệch như văn bản thật: vài tiếng xuất hiện ở hầu hết các đoạn. */
    private String text(int words) {
        var text = new StringBuilder();
        for (int i = 0; i < words; i++) {
            int rank = (int) (SYLLABLES * Math.pow(random.nextDouble(), 3));
            text.append("bcdghklmnrst".charAt(rank % 12)).append("aăâeêioôơuưy".charAt(rank / 12 % 12))
                    .append("cmnptu".charAt(rank / 144)).append(' ');
        }
        return text.toString();
    }

    private User user() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("A");
        user.setPasswordHash("x");
        return users.save(user);
    }

    private long document(User owner, int chunks) {
        var d = new Document();
        d.setUser(owner);
        d.setTitle("t");
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/t.pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256("a".repeat(64));
        d.setStatus(DocumentStatus.READY);
        long id = documents.save(d).getId();
        var rows = new ArrayList<Object[]>();
        for (int i = 0; i < chunks; i++) {
            rows.add(new Object[] {id, i / 3 + 1, i, text(500), 500,
                new EmbeddingConverter().convertToDatabaseColumn(vector()), "m1"});
        }
        // một giao dịch cho cả lô: mỗi dòng một lần commit thì riêng phần chuẩn bị mất vài phút
        transaction.executeWithoutResult(status -> jdbc.batchUpdate("insert into document_chunks (document_id, page_number, chunk_index, content, token_count,"
                + " embedding, embedding_model) values (?, ?, ?, ?, ?, ?, ?)", rows));
        return id;
    }
}
