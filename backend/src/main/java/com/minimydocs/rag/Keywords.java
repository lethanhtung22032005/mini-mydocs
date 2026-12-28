package com.minimydocs.rag;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Đổi câu hỏi thành chuỗi tìm trên chỉ mục FULLTEXT ngram; MySQL tự tách thành từng cặp ký tự. */
final class Keywords {
    /** Thời gian truy vấn tăng theo số cặp ký tự; câu hỏi thường ngắn hơn mức này. */
    static final int MAX_LENGTH = 100;

    private Keywords() {}

    static String of(String question) {
        var normalized = Normalizer.normalize(question, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        var words = Arrays.stream(normalized.split("[^\\p{L}\\p{N}\\p{M}]+")).filter(w -> !w.isEmpty()).distinct()
                .collect(Collectors.joining(" "));
        return words.codePointCount(0, words.length()) <= MAX_LENGTH ? words
                : words.substring(0, words.offsetByCodePoints(0, MAX_LENGTH));
    }
}
