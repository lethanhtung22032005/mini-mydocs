package com.minimydocs.ai;

/** Gọi Gemini nhận chữ dần. Đóng {@link Response} thì kết nối đứt ngay, không đọc tiếp. */
public interface ChatStream {

    /** Một phần câu trả lời; mọi trường có thể null. {@code finishReason} chỉ có ở phần cuối. */
    record Chunk(String text, Integer promptTokens, Integer completionTokens, String finishReason) {}

    interface Response extends Iterable<Chunk>, AutoCloseable {
        @Override
        void close();
    }

    Response open(String system, String user);
}
