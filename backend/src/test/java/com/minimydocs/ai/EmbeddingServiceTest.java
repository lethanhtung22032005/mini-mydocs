package com.minimydocs.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

class EmbeddingServiceTest {

    final EmbeddingModel model = mock(EmbeddingModel.class);
    final List<Integer> batches = new ArrayList<>();

    private EmbeddingService service(String key) {
        return new EmbeddingService(model, new AiSettings(key, Duration.ofSeconds(1), null), "gemini-embedding-001");
    }

    private void answerWithTextNumber() {
        when(model.embed(anyList())).thenAnswer(call -> {
            List<String> texts = call.getArgument(0);
            batches.add(texts.size());
            return texts.stream().map(t -> new float[] {Float.parseFloat(t)}).toList();
        });
    }

    private static List<String> texts(int n) {
        return IntStream.range(0, n).mapToObj(String::valueOf).toList();
    }

    @Test
    void goiTheoLoToiDa100VaGiuThuTu() {
        answerWithTextNumber();

        var vectors = service("k").embed(texts(250), () -> true);

        assertThat(batches).containsExactly(100, 100, 50);
        assertThat(vectors).hasSize(250);
        assertThat(vectors.get(249)).containsExactly(249f);
        assertThat(service("k").model()).isEqualTo("gemini-embedding-001");
    }

    @Test
    void khongCoKeyThiKhongGoi() {
        assertThatThrownBy(() -> service(" ").embed(texts(1), () -> true)).isInstanceOf(AiUnavailableException.class);
        verifyNoInteractions(model);
    }

    @Test
    void loiHoacSoVectorThieuBaoAiUnavailable() {
        when(model.embed(anyList())).thenThrow(new IllegalStateException("429"));
        assertThatThrownBy(() -> service("k").embed(texts(2), () -> true)).isInstanceOf(AiUnavailableException.class);

        var other = mock(EmbeddingModel.class);
        when(other.embed(anyList())).thenReturn(List.of(new float[] {1}));
        var broken = new EmbeddingService(other, new AiSettings("k", Duration.ofSeconds(1), null), "m");
        assertThatThrownBy(() -> broken.embed(texts(2), () -> true)).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void dungGiuaChungKhiKhongConCan() {
        answerWithTextNumber();
        var calls = new int[1];

        var vectors = service("k").embed(texts(250), () -> calls[0]++ < 1);

        assertThat(vectors).isNull();
        verify(model).embed(anyList()); // chỉ một lô
    }
}
