package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.google.genai.errors.ClientException;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** FR-SUM-07: mỗi lần gọi Gemini ghi một dòng ai_usage_logs, không chứa nội dung. */
@SpringBootTest(properties = "app.ai.api-key=khoa-gia")
class AiUsageTest extends MySqlTest {

    @Autowired SummaryGenerator generator;
    @Autowired EmbeddingService embeddings;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ChatModel chat;
    @MockitoBean EmbeddingModel embeddingModel;

    static final String JSON = "{\"overview\":\"o\",\"keyPoints\":[{\"point\":\"p\",\"pages\":[1]}],\"keywords\":[]}";
    final List<SummaryGenerator.Section> sections = List.of(new SummaryGenerator.Section(1, "BI-MAT"));
    long userId;

    @BeforeEach
    void nguoiDung() {
        var user = new User();
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setFullName("A");
        user.setPasswordHash("x");
        userId = users.save(user).getId();
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                ChatResponseMetadata.builder().usage(new DefaultUsage(120, 30)).build());
    }

    private List<Map<String, Object>> rows() {
        return jdbc.queryForList("select * from ai_usage_logs where user_id = ? order by id", userId);
    }

    @Test
    void ghiTokenVaThoiGianKhiThanhCong() {
        when(chat.call(any(Prompt.class))).thenReturn(reply(JSON));

        AiUsage.in(userId, null, () -> generator.generate(sections, "vi", SummaryStyle.KEY_POINTS, List.of()));

        assertThat(rows()).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("operation", "SUMMARY").containsEntry("status", "SUCCESS")
                    .containsEntry("model", "gemini-3.8-flash").containsEntry("input_tokens", 120)
                    .containsEntry("output_tokens", 30).containsEntry("error_code", null);
            assertThat((Integer) r.get("latency_ms")).isNotNegative();
            assertThat(r.values().toString()).doesNotContain("BI-MAT");
        });
    }

    @Test
    void ghiMaLoiKhiGeminiLoiVaKhiTraSaiCauTruc() {
        when(chat.call(any(Prompt.class)))
                .thenReturn(reply("rác"))
                .thenThrow(new RuntimeException("x", new ClientException(429, "RESOURCE_EXHAUSTED", "quota")));

        assertThatThrownBy(() -> AiUsage.in(userId, null, () -> generator.generate(sections, "vi", SummaryStyle.KEY_POINTS, List.of())))
                .isInstanceOf(AiUnavailableException.class);

        assertThat(rows()).extracting(r -> r.get("status") + " " + r.get("error_code"))
                .containsExactly("ERROR INVALID_OUTPUT", "ERROR HTTP_429");
    }

    @Test
    void moiLoEmbeddingMotDongVaTaiLieuDaXoaVanGhiDuoc() {
        when(embeddingModel.embed(anyList())).thenAnswer(c ->
                ((List<?>) c.getArgument(0)).stream().map(t -> new float[] {1}).toList());

        AiUsage.in(userId, 999_999L, () -> embeddings.embed(Collections.nCopies(150, "a"), () -> true));

        assertThat(rows()).hasSize(2).allSatisfy(r ->
                assertThat(r).containsEntry("operation", "EMBEDDING").containsEntry("status", "SUCCESS")
                        .containsEntry("document_id", null).containsEntry("model", "gemini-embedding-001"));
    }

    @Test
    void ngoaiPhamViThiKhongGhiVaVanChay() {
        when(chat.call(any(Prompt.class))).thenReturn(reply(JSON));
        long before = jdbc.queryForObject("select count(*) from ai_usage_logs", Long.class);

        assertThat(generator.generate(sections, "vi", SummaryStyle.KEY_POINTS, List.of()).overview()).isEqualTo("o");

        assertThat(jdbc.queryForObject("select count(*) from ai_usage_logs", Long.class)).isEqualTo(before);
    }
}
