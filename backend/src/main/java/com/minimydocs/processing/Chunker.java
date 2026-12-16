package com.minimydocs.processing;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Làm sạch văn bản rồi chia chunk theo từng trang (chunk không vắt qua trang để trích dẫn đúng số trang).
 * Tự chia thay cho TokenTextSplitter vì bộ đó không hỗ trợ chồng lấn. Token ước lượng 4 ký tự = 1 token.
 */
@Component
public class Chunker {
    static final int MAX_CHARS = 2400;          // ~600 token
    private static final int MIN_CHARS = 1200;  // không cắt sớm hơn mức này
    private static final int OVERLAP_CHARS = 320; // ~80 token
    private static final int CHARS_PER_TOKEN = 4;

    private static final int EDGE_LINES = 2;          // số dòng đầu/cuối trang xét là header/footer
    private static final int MIN_PAGES_FOR_EDGES = 3;
    private static final double REPEAT_RATIO = 0.6;

    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern PAGE_NUMBER = Pattern.compile(
            "(?iu)(trang|page)\\s*\\d+(\\s*[/|]\\s*\\d+)?|^[-–\\s]*\\d+(\\s*/\\s*\\d+)?[-–\\s]*$");

    public List<TextChunk> split(List<PageText> pages) {
        List<List<String>> lines = pages.stream().map(p -> cleanLines(p.text())).toList();
        Set<String> repeated = repeatedEdges(lines);
        var chunks = new ArrayList<TextChunk>();
        for (int i = 0; i < pages.size(); i++) {
            String text = withoutEdges(lines.get(i), repeated);
            for (String piece : cut(text)) {
                chunks.add(new TextChunk(pages.get(i).pageNumber(), chunks.size(), piece,
                        (piece.length() + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN));
            }
        }
        return chunks;
    }

    private static List<String> cleanLines(String raw) {
        return Arrays.stream(Normalizer.normalize(raw, Normalizer.Form.NFC).split("\\R"))
                .map(Chunker::cleanLine)
                .filter(l -> !l.isEmpty())
                .toList();
    }

    private static String cleanLine(String line) {
        // bỏ ký tự điều khiển, ký tự ẩn và surrogate lẻ (MySQL không lưu được)
        String visible = line.codePoints()
                .filter(cp -> Character.isWhitespace(cp) || switch (Character.getType(cp)) {
                    case Character.CONTROL, Character.FORMAT, Character.SURROGATE -> false;
                    default -> true;
                })
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        return SPACES.matcher(visible).replaceAll(" ").strip();
    }

    private static Set<String> edgeKeys(List<String> lines) {
        var keys = new HashSet<String>();
        for (int i = 0; i < lines.size(); i++) {
            if (isEdge(i, lines.size())) keys.add(key(lines.get(i)));
        }
        return keys;
    }

    private static boolean isEdge(int index, int size) {
        return index < EDGE_LINES || index >= size - EDGE_LINES;
    }

    /** Số trang được che đi để "Trang 1" và "Trang 2" coi là một dòng; số khác giữ nguyên. */
    private static String key(String line) {
        return PAGE_NUMBER.matcher(line).replaceAll("#");
    }

    private static Set<String> repeatedEdges(List<List<String>> pages) {
        var withText = pages.stream().filter(p -> !p.isEmpty()).toList();
        if (withText.size() < MIN_PAGES_FOR_EDGES) return Set.of();
        var count = new HashMap<String, Integer>();
        withText.forEach(p -> edgeKeys(p).forEach(k -> count.merge(k, 1, Integer::sum)));
        int needed = Math.max(MIN_PAGES_FOR_EDGES, (int) Math.ceil(withText.size() * REPEAT_RATIO));
        return count.entrySet().stream().filter(e -> e.getValue() >= needed)
                .map(e -> e.getKey()).collect(Collectors.toSet());
    }

    private static String withoutEdges(List<String> lines, Set<String> repeated) {
        var kept = new ArrayList<String>();
        for (int i = 0; i < lines.size(); i++) {
            if (!(isEdge(i, lines.size()) && repeated.contains(key(lines.get(i))))) kept.add(lines.get(i));
        }
        return String.join("\n", kept);
    }

    private static List<String> cut(String text) {
        var pieces = new ArrayList<String>();
        int start = 0;
        while (text.length() - start > MAX_CHARS) {
            int end = breakPoint(text, start);
            pieces.add(text.substring(start, end).strip());
            start = nextStart(text, end);
        }
        String rest = text.substring(start).strip();
        if (!rest.isEmpty()) pieces.add(rest);
        return pieces;
    }

    /** Ưu tiên cắt ở hết dòng, rồi hết câu, rồi khoảng trắng; bí quá thì cắt cứng. */
    private static int breakPoint(String text, int start) {
        int min = start + MIN_CHARS;
        String window = text.substring(min, start + MAX_CHARS);
        int newline = window.lastIndexOf('\n');
        if (newline >= 0) return min + newline;
        int sentence = window.lastIndexOf(". ");
        if (sentence >= 0) return min + sentence + 1;
        int space = window.lastIndexOf(' ');
        if (space >= 0) return min + space;
        return onCodePoint(text, start + MAX_CHARS);
    }

    /** Lùi lại để chồng lấn, bắt đầu ở đầu một từ. */
    private static int nextStart(String text, int end) {
        for (int i = end - OVERLAP_CHARS; i < end; i++) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\n') return i + 1;
        }
        return onCodePoint(text, end - OVERLAP_CHARS);
    }

    private static int onCodePoint(String text, int index) {
        return Character.isLowSurrogate(text.charAt(index)) ? index - 1 : index;
    }
}
