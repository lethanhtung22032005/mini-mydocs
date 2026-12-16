package com.minimydocs.ai;

/** Kiểu tóm tắt (FR-SUM-08). {@code KEY_POINTS} là bản mặc định của MVP. */
public enum SummaryStyle {
    BRIEF(5, "Kiểu ngắn: overview 2–3 câu; 3–5 ý chính, mỗi ý một câu; 3–5 từ khóa."),
    DETAILED(20, "Kiểu chi tiết: overview 6–10 câu; 10–20 ý, mỗi ý 1–3 câu, giữ số liệu và ví dụ; 5–10 từ khóa."),
    KEY_POINTS(10, "Gồm: overview 3–5 câu; keyPoints 5–10 ý, mỗi ý có pages; keywords 5–10 từ khóa."),
    QUIZ(10, "Câu hỏi ôn tập: overview 1–2 câu nói nội dung cần ôn; mỗi keyPoint là một câu hỏi trong point, "
            + "đáp án ngắn trong answer, trang chứa đáp án trong pages; 5–10 câu; 5–10 từ khóa.");

    private final int maxItems;
    private final String instruction;

    SummaryStyle(int maxItems, String instruction) {
        this.maxItems = maxItems;
        this.instruction = instruction;
    }

    int maxItems() {
        return maxItems;
    }

    String instruction() {
        return instruction;
    }
}
