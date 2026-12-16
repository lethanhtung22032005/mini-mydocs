package com.minimydocs.ai;

import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.FinishReason;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GenerateContentResponseUsageMetadata;
import com.google.genai.types.Part;
import java.util.Iterator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Dùng thẳng client Gemini: {@code ChatModel.stream} của Spring AI 1.1.8 gom hết câu trả lời mới phát ra khi đọc
 * theo kiểu chặn, và không đóng kết nối khi hủy.
 */
@Component
class GeminiChatStream implements ChatStream {
    private final Client client;
    private final String model;
    private final float temperature;

    GeminiChatStream(Client client, @Value("${spring.ai.google.genai.chat.options.model}") String model,
            @Value("${spring.ai.google.genai.chat.options.temperature}") float temperature) {
        this.client = client;
        this.model = model;
        this.temperature = temperature;
    }

    @Override
    public Response open(String system, String user) {
        var config = GenerateContentConfig.builder()
                .systemInstruction(Content.fromParts(Part.fromText(system)))
                .temperature(temperature)
                .build();
        var stream = client.models.generateContentStream(model, user, config);
        return new Response() {
            @Override
            public Iterator<Chunk> iterator() {
                var responses = stream.iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return responses.hasNext();
                    }

                    @Override
                    public Chunk next() {
                        return chunk(responses.next());
                    }
                };
            }

            @Override
            public void close() {
                stream.close();
            }
        };
    }

    private static ChatStream.Chunk chunk(GenerateContentResponse response) {
        var usage = response.usageMetadata();
        var finish = response.candidates()
                .flatMap(list -> list.stream().findFirst())
                .flatMap(candidate -> candidate.finishReason())
                .map(FinishReason::toString)
                .orElse(null);
        return new ChatStream.Chunk(response.text(),
                usage.flatMap(GenerateContentResponseUsageMetadata::promptTokenCount).orElse(null),
                usage.flatMap(GenerateContentResponseUsageMetadata::candidatesTokenCount).orElse(null), finish);
    }
}
