package com.minimydocs.rag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Chọn phần của đoạn để làm trích dẫn: luôn nguyên văn, bắt đầu ở đầu câu nếu được. */
public final class Excerpts {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}\\p{M}]+");
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?…。！？](?=\\s)|\\n");
    /** Câu dài hơn mức này thì xét thêm các điểm bắt đầu giữa câu. */
    private static final int STEP = 100;

    private Excerpts() {}

    private record Word(int start, int end, String text) {}

    /** Cửa sổ tối đa {@code max} ký tự chứa nhiều từ và cặp từ của {@code query} nhất; không khớp gì thì lấy phần đầu. */
    public static String best(String content, String query, int max) {
        if (content.codePointCount(0, content.length()) <= max) return content;
        var words = words(content);
        var wanted = terms(words(query));
        // Từ càng hiếm trong đoạn càng giúp định vị; "đồng", "bên" có ở khắp nơi thì gần như không tính
        Map<String, Integer> frequency = new HashMap<>();
        for (int i = 0; i < words.size(); i++) {
            for (var term : termsAt(words, i)) if (wanted.contains(term)) frequency.merge(term, 1, Integer::sum);
        }
        int best = 0;
        double bestScore = 0;
        for (int first : starts(content, words)) {
            int from = words.get(first).start();
            int to = end(content, from, max);
            double score = 0;
            Set<String> seen = new HashSet<>();
            for (int i = first; i < words.size() && words.get(i).end() <= to; i++) {
                for (var term : termsAt(words, i)) {
                    if (frequency.containsKey(term) && seen.add(term)) score += 1.0 / frequency.get(term);
                }
            }
            // Bằng điểm thì lấy cửa sổ bắt đầu muộn hơn, tức sát câu cần tìm hơn
            if (score > 0 && score >= bestScore - 1e-9) {
                best = first == 0 ? 0 : from;
                bestScore = Math.max(score, bestScore);
            }
        }
        return content.substring(best, end(content, best, max)).stripTrailing();
    }

    private static int end(String content, int from, int max) {
        return content.codePointCount(from, content.length()) <= max ? content.length()
                : content.offsetByCodePoints(from, max);
    }

    /** Chỉ số các từ được phép đứng đầu trích dẫn. */
    private static List<Integer> starts(String content, List<Word> words) {
        var result = new ArrayList<Integer>();
        int last = 0;
        for (int i = 0; i < words.size(); i++) {
            int from = words.get(i).start();
            if (i == 0 || from - last >= STEP
                    || SENTENCE_END.matcher(content).region(words.get(i - 1).end(), from).useTransparentBounds(true).find()) {
                result.add(i);
                last = from;
            }
        }
        return result;
    }

    private static List<Word> words(String text) {
        var result = new ArrayList<Word>();
        var matcher = WORD.matcher(text);
        while (matcher.find()) {
            result.add(new Word(matcher.start(), matcher.end(), matcher.group().toLowerCase(Locale.ROOT)));
        }
        return result;
    }

    private static Set<String> terms(List<Word> words) {
        var into = new HashSet<String>();
        for (int i = 0; i < words.size(); i++) into.addAll(termsAt(words, i));
        return into;
    }

    /** Từ thứ i và cặp (từ trước, từ thứ i): tiếng Việt cần cặp để phân biệt "chấm dứt" với "chấm" đứng riêng. */
    private static List<String> termsAt(List<Word> words, int i) {
        var word = words.get(i).text();
        return i == 0 ? List.of(word) : List.of(word, words.get(i - 1).text() + " " + word);
    }
}
