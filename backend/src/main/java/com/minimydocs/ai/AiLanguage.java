package com.minimydocs.ai;

import java.util.Locale;

/** Ngôn ngữ AI dùng để trả lời, tóm tắt và viết wiki (FR-PRF-03); mã lưu trong {@code users.ai_language}. */
public enum AiLanguage {
    VI("tiếng Việt"), EN("tiếng Anh"), JA("tiếng Nhật");

    /** Các mã hồ sơ được nhận. */
    public static final String CODES = "vi|en|ja";

    private final String promptName;

    AiLanguage(String promptName) {
        this.promptName = promptName;
    }

    /** Mã lạ hoặc null thì dùng tiếng Việt. */
    public static AiLanguage of(String code) {
        for (var language : values()) {
            if (language.code().equals(code)) return language;
        }
        return VI;
    }

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Tên ngôn ngữ trong prompt (prompt viết bằng tiếng Việt). */
    public String promptName() {
        return promptName;
    }
}
