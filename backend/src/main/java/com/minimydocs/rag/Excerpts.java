package com.minimydocs.rag;

import java.text.Normalizer;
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
    private static final String CJK = "\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}";
    /** Tiếng Nhật, Trung không có dấu cách nên mỗi ký tự là một từ; cặp từ lo phần phân biệt. */
    private static final Pattern WORD = Pattern.compile("[" + CJK + "]|[\\p{L}\\p{N}\\p{M}&&[^" + CJK + "]]+");
    /** Dấu chấm sau số một, hai chữ số ("Điều 5. Sửa chữa") là đánh số, không phải hết câu. */
    private static final Pattern SENTENCE_END = Pattern.compile("[。！？]|[!?…](?=\\s)|(?<!\\s\\d{1,2})\\.(?=\\s)|\\n");
    /** Câu dài hơn mức này thì xét thêm các điểm bắt đầu giữa câu. */
    private static final int STEP = 25;
    /** Bắt đầu giữa câu chỉ đáng khi khớp nhiều hơn rõ. */
    private static final double MID_SENTENCE_GAIN = 1.1;

    /** Câu trả lời quyết định, câu hỏi chỉ phân định khi gần bằng nhau. */
    private static final double ANSWER_WEIGHT = 10;

    private Excerpts() {}

    private record Word(int start, int end, String text) {}

    private record Start(int word, int position, boolean sentence) {}

    /** Cửa sổ tối đa {@code max} ký tự chứa nhiều từ và cặp từ của {@code query} nhất; không khớp gì thì lấy phần đầu. */
    public static String best(String content, String query, int max) {
        return best(content, query, "", max);
    }

    /** Như trên, nhưng từ của câu trả lời nặng hơn từ của câu hỏi: đoạn trích phải chứa đáp án chứ không chỉ nhắc lại câu hỏi. */
    public static String best(String content, String question, String answer, int max) {
        if (content.codePointCount(0, content.length()) <= max) return content;
        var words = words(content);
        var asked = terms(words(Normalizer.normalize(question, Normalizer.Form.NFC)));
        var answered = terms(words(Normalizer.normalize(answer, Normalizer.Form.NFC)));
        // Từ càng hiếm trong đoạn càng giúp định vị; "đồng", "bên" có ở khắp nơi thì gần như không tính
        Map<String, Integer> frequency = new HashMap<>();
        for (int i = 0; i < words.size(); i++) {
            for (var term : termsAt(words, i)) {
                if (asked.contains(term) || answered.contains(term)) frequency.merge(term, 1, Integer::sum);
            }
        }
        Map<String, Double> weights = new HashMap<>();
        frequency.forEach((term, count) -> weights.put(term, (answered.contains(term) ? ANSWER_WEIGHT : 1) / count));
        var starts = starts(content, words);
        Start best = null;
        double bestScore = 0;
        for (var start : starts) {
            if (!start.sentence()) continue;
            double score = score(words, start, end(content, start.position(), max), weights);
            // Bằng điểm thì lấy câu muộn hơn, tức sát chỗ cần tìm hơn
            if (score > 0 && score >= bestScore - 1e-9) {
                best = start;
                bestScore = Math.max(score, bestScore);
            }
        }
        double needed = bestScore * MID_SENTENCE_GAIN;
        for (var start : starts) {
            if (start.sentence()) continue;
            double score = score(words, start, end(content, start.position(), max), weights);
            if (score > needed + 1e-9) {
                best = start;
                needed = score;
            }
        }
        if (best == null) return content.substring(0, end(content, 0, max));
        int from = best.position();
        if (end(content, from, max) == content.length()) {
            // Chạm cuối đoạn thì còn chỗ trống: thêm các câu đứng trước làm ngữ cảnh
            from = Math.min(from, firstReachingEnd(content, starts, true, max));
            // Câu đứng trước dài quá nên đoạn trích còn cụt: đành bắt đầu giữa câu đó
            if (content.length() - from < max / 2) from = Math.min(from, firstReachingEnd(content, starts, false, max));
        }
        return content.substring(from, end(content, from, max)).stripTrailing();
    }

    private static int firstReachingEnd(String content, List<Start> starts, boolean sentenceOnly, int max) {
        return starts.stream().filter(s -> s.sentence() || !sentenceOnly).mapToInt(Start::position)
                .filter(p -> end(content, p, max) == content.length()).findFirst().orElse(content.length());
    }

    private static double score(List<Word> words, Start start, int to, Map<String, Double> weights) {
        double score = 0;
        Set<String> seen = new HashSet<>();
        for (int i = start.word(); i < words.size() && words.get(i).end() <= to; i++) {
            for (var term : termsAt(words, i)) {
                if (weights.containsKey(term) && seen.add(term)) score += weights.get(term);
            }
        }
        return score;
    }

    private static int end(String content, int from, int max) {
        return content.codePointCount(from, content.length()) <= max ? content.length()
                : content.offsetByCodePoints(from, max);
    }

    /** Các chỗ trích dẫn được phép bắt đầu: đầu câu, và trong câu dài thì cứ khoảng STEP ký tự một chỗ. */
    private static List<Start> starts(String content, List<Word> words) {
        var result = new ArrayList<Start>();
        int last = 0;
        for (int i = 0; i < words.size(); i++) {
            int from = words.get(i).start();
            boolean sentence = i == 0 || SENTENCE_END.matcher(content).region(words.get(i - 1).end(), from)
                    .useTransparentBounds(true).find();
            if (sentence || from - last >= STEP) {
                int position = i == 0 ? 0 : withPrefix(content, from);
                // "450.000": không bắt đầu ở giữa một số
                if (!sentence && position < from && Character.isDigit(content.codePointBefore(position))) continue;
                result.add(new Start(i, position, sentence));
                last = from;
            }
        }
        return result;
    }

    /** Lùi về để giữ dấu dính liền phía trước: "(", "“", "-5%". */
    private static int withPrefix(String content, int from) {
        while (from > 0) {
            int before = content.codePointBefore(from);
            if (Character.isWhitespace(before) || Character.isLetterOrDigit(before)
                    || Character.getType(before) == Character.NON_SPACING_MARK || "。！？".indexOf(before) >= 0) break;
            from -= Character.charCount(before);
        }
        // Dấu đóng ("」", ")") thuộc về câu trước
        while (from < content.length() && isClosing(content.codePointAt(from))) {
            from += Character.charCount(content.codePointAt(from));
        }
        return from;
    }

    private static boolean isClosing(int c) {
        return Character.getType(c) == Character.END_PUNCTUATION || Character.getType(c) == Character.FINAL_QUOTE_PUNCTUATION;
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
