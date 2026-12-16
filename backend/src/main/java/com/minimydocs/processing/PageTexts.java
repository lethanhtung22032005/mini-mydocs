package com.minimydocs.processing;

import java.util.ArrayList;
import java.util.List;

/** Ghép các chunk liên tiếp của một trang thành chữ cả trang, bỏ đoạn chồng lấn (cho tóm tắt). */
public final class PageTexts {
    /** Trùng ngắn hơn mức này coi là ngẫu nhiên, không phải chồng lấn do chia chunk. */
    private static final int MIN_OVERLAP = 20;

    private PageTexts() {}

    public static List<PageText> merge(List<PageText> chunks) {
        var pages = new ArrayList<PageText>();
        for (var chunk : chunks) {
            var last = pages.isEmpty() ? null : pages.getLast();
            if (last == null || last.pageNumber() != chunk.pageNumber()) {
                pages.add(chunk);
                continue;
            }
            int overlap = overlap(last.text(), chunk.text());
            var rest = chunk.text().substring(overlap);
            pages.set(pages.size() - 1,
                    new PageText(last.pageNumber(), last.text() + (overlap == 0 ? "\n" : "") + rest));
        }
        return pages;
    }

    /** Độ dài phần cuối của before trùng phần đầu của after (chồng lấn tối đa vài trăm ký tự). */
    private static int overlap(String before, String after) {
        int max = Math.min(Math.min(before.length(), after.length()), Chunker.MAX_CHARS / 4);
        for (int length = max; length >= MIN_OVERLAP; length--) {
            if (before.regionMatches(before.length() - length, after, 0, length)) return length;
        }
        return 0;
    }
}
