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
    private static final int OVERLAP_CHARS = 240; // ~10%
    private static final int CHARS_PER_TOKEN = 4;

    private static final int EDGE_LINES = 2;          // số dòng đầu/cuối trang xét là header/footer
    private static final int MIN_PAGES_FOR_EDGES = 3;
    private static final double REPEAT_RATIO = 0.5;

    private static final int MAX_LABEL_CHARS = 100; // header/footer dài hơn mức này không xét
    private static final int MAX_MARKS = 30;         // dấu tổ hợp liên tiếp (NFC chạy bậc hai nếu quá dài)

    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
    /** "Trang 3 / 10" chiếm cả dòng, hoặc ngăn với tên tài liệu bằng gạch. */
    private static final Pattern PAGE_LABEL = Pattern.compile(
            "(?iu)(?<=^|[-–|•] )(trang|page) ?\\d+( ?[/|] ?\\d+)?(?=$| [-–|•])");
    private static final Pattern BARE_NUMBER = Pattern.compile("[-–]? ?(\\d{1,6})( ?/ ?\\d{1,6})? ?[-–]?");

    public List<TextChunk> split(List<PageText> pages) {
        List<List<String>> lines = pages.stream().map(p -> cleanLines(p.text())).toList();
        Set<String> repeated = repeatedEdges(pages, lines);
        var chunks = new ArrayList<TextChunk>();
        for (int i = 0; i < pages.size(); i++) {
            String text = withoutEdges(pages.get(i).pageNumber(), lines.get(i), repeated);
            for (String piece : cut(text)) {
                chunks.add(new TextChunk(pages.get(i).pageNumber(), chunks.size(), piece,
                        (piece.length() + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN));
            }
        }
        return chunks;
    }

    private static List<String> cleanLines(String raw) {
        return Arrays.stream(raw.split("\\R"))
                .map(Chunker::cleanLine)
                .filter(l -> !l.isEmpty())
                .collect(Collectors.collectingAndThen(Collectors.toList(), Chunker::joinHyphenated));
    }

    /** "infor-" + "mation system" thành "information" và "system": chỉ nối khi hai bên là chữ thường. */
    private static List<String> joinHyphenated(List<String> lines) {
        for (int i = 0; i + 1 < lines.size(); i++) {
            String line = lines.get(i);
            String next = lines.get(i + 1);
            int end = line.length() - 1;
            if (end < 1 || line.charAt(end) != '-' || !Character.isLowerCase(line.charAt(end - 1))
                    || !Character.isLowerCase(next.charAt(0))) continue;
            int space = next.indexOf(' ');
            lines.set(i, line.substring(0, end) + (space < 0 ? next : next.substring(0, space)));
            if (space < 0) lines.remove(i + 1);
            else lines.set(i + 1, next.substring(space + 1));
        }
        return lines;
    }

    /** Bỏ ký tự điều khiển, ký tự ẩn, surrogate lẻ (MySQL không lưu được), cắt chuỗi dấu rồi chuẩn hóa NFC. */
    private static String cleanLine(String line) {
        var visible = new StringBuilder(line.length());
        int marks = 0;
        for (int i = 0; i < line.length(); ) {
            int cp = line.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (!Character.isWhitespace(cp) && (type == Character.CONTROL || type == Character.FORMAT
                    || type == Character.SURROGATE)) continue;
            boolean mark = type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK;
            marks = mark ? marks + 1 : 0;
            if (marks <= MAX_MARKS) visible.appendCodePoint(cp);
        }
        return SPACES.matcher(Normalizer.normalize(visible, Normalizer.Form.NFC)).replaceAll(" ").strip();
    }

    /** Số dòng mỗi đầu trang được xét; luôn chừa ít nhất một dòng ruột, trang 1–2 dòng không xét. */
    private static int edgeSize(int lines) {
        return Math.min(EDGE_LINES, Math.max(0, lines - 1) / 2);
    }

    private static boolean isEdge(int index, int size) {
        return index < edgeSize(size) || index >= size - edgeSize(size);
    }

    /**
     * Khóa so trùng giữa các trang. Nhãn "Trang N" được che số. Số đứng một mình ở dòng đầu/cuối chỉ trùng
     * khi tăng đúng theo số trang (cùng độ lệch), nên số liệu thật không bị coi là số trang.
     * Trả null nếu dòng không thể là header/footer.
     */
    private static String key(int page, List<String> lines, int index) {
        String line = lines.get(index);
        if (line.length() > MAX_LABEL_CHARS || line.codePoints().noneMatch(Character::isLetterOrDigit)) return null;
        if (index == 0 || index == lines.size() - 1) {
            var bare = BARE_NUMBER.matcher(line);
            if (bare.matches()) return "#số" + (Integer.parseInt(bare.group(1)) - page);
        }
        return PAGE_LABEL.matcher(line).replaceAll("#trang");
    }

    private static Set<String> repeatedEdges(List<PageText> pages, List<List<String>> lines) {
        var count = new HashMap<String, Integer>();
        int withText = 0;
        for (int p = 0; p < pages.size(); p++) {
            var page = lines.get(p);
            if (page.isEmpty()) continue;
            withText++;
            var keys = new HashSet<String>();
            for (int i = 0; i < page.size(); i++) {
                String key = isEdge(i, page.size()) ? key(pages.get(p).pageNumber(), page, i) : null;
                if (key != null) keys.add(key);
            }
            keys.forEach(k -> count.merge(k, 1, Integer::sum));
        }
        if (withText < MIN_PAGES_FOR_EDGES) return Set.of();
        int needed = Math.max(MIN_PAGES_FOR_EDGES, (int) Math.ceil(withText * REPEAT_RATIO));
        return count.entrySet().stream().filter(e -> e.getValue() >= needed)
                .map(e -> e.getKey()).collect(Collectors.toSet());
    }

    private static String withoutEdges(int page, List<String> lines, Set<String> repeated) {
        var kept = new ArrayList<String>();
        for (int i = 0; i < lines.size(); i++) {
            String key = isEdge(i, lines.size()) ? key(page, lines, i) : null;
            if (key == null || !repeated.contains(key)) kept.add(lines.get(i));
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
