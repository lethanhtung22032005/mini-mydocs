package com.minimydocs.wiki;

import com.minimydocs.ai.AiLanguage;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Ghép trang wiki từ phần thân Gemini viết (FR-WIKI-01, 04). Tiêu đề, liên kết tới tài liệu gốc và liên kết giữa các
 * trang do ứng dụng thêm vào, không lấy từ mô hình; liên kết trong câu trả lời của mô hình bị bỏ.
 */
public final class WikiMarkdown {
    public static final String INDEX_SLUG = "muc-luc";
    private static final int MAX_SLUG = 80;
    private static final int MAX_BLURB = 180;

    /** APP: liên kết trong giao diện web; FILE: liên kết giữa các file .md (thư mục wiki, file zip). */
    public enum Links {
        APP, FILE
    }

    /** Một dòng của mục lục; {@code body} null là trang chưa tạo được. */
    public record Entry(String title, String slug, String body) {}

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_SLUG = Pattern.compile("[^a-z0-9]+");
    private static final Pattern FENCE_START = Pattern.compile("\\A\\s*```[a-zA-Z]*[ \\t]*\\R");
    private static final Pattern FENCE_END = Pattern.compile("\\R?[ \\t]*```\\s*\\z");
    private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern REFERENCE_LINK = Pattern.compile("(?m)^\\s*\\[[^\\]]+\\]:\\s*\\S+.*$");
    private static final Pattern AUTOLINK = Pattern.compile("<((?:https?|ftp|mailto|file):[^>\\s]*)>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern URL = Pattern.compile("(?i)(?:\\b(?:https?|ftp|file):|\\bwww\\.|(?<![\\w/])//)\\S+");
    /** Còn sót "](" (ngoặc lồng, entity trong đích) thì tách ra để không còn là cú pháp liên kết/ảnh. */
    private static final Pattern LINK_OPEN = Pattern.compile("\\]\\s*\\(");
    private static final Pattern REFERENCE = Pattern.compile("\\]\\s*:");
    private static final Pattern REFERENCE_USE = Pattern.compile("\\]\\s*\\[");
    private static final Pattern SCRIPT = Pattern.compile("(?is)<(script|style)\\b.*?</\\1\\s*>");
    private static final Pattern TAG = Pattern.compile("</?[a-zA-Z][^<>]*>");
    private static final Pattern H1 = Pattern.compile("(?m)^#[ \\t]+");
    private static final String PAGE_LIST = "\\d{1,6}(?:\\s*[–-]\\s*\\d{1,6})?(?:\\s*[,、]\\s*\\d{1,6}(?:\\s*[–-]\\s*\\d{1,6})?)*";
    /** "(trang 3)" như prompt yêu cầu; khi viết tiếng Nhật mô hình hay đổi thành "（trang 3）" hoặc "（3ページ）". */
    private static final Pattern PAGE_REF = Pattern.compile("[(（]\\s*(?:(?i:trang|tr\\.|pages?|p\\.)\\s*(" + PAGE_LIST
            + ")|(" + PAGE_LIST + ")\\s*ページ)\\s*[)）]");
    /** Số trang tối đa 300 (SRS), giới hạn chữ số để không tràn int. */
    private static final Pattern RANGE = Pattern.compile("(\\d{1,6})(?:\\s*[–-]\\s*(\\d{1,6}))?");
    private static final Pattern MARKDOWN_SPECIAL = Pattern.compile("([\\\\`*_\\[\\]<>#|~])");

    private WikiMarkdown() {}

    /** Không dấu, chữ thường, kết thúc bằng id tài liệu nên không trùng nhau và không trùng {@link #INDEX_SLUG}. */
    public static String slug(String title, long documentId) {
        var plain = MARKS.matcher(Normalizer.normalize(title == null ? "" : title, Normalizer.Form.NFD))
                .replaceAll("").replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
        var base = NOT_SLUG.matcher(plain).replaceAll("-").replaceAll("^-+|-+$", "");
        var suffix = "-" + documentId;
        if (base.length() > MAX_SLUG - suffix.length()) {
            base = base.substring(0, MAX_SLUG - suffix.length()).replaceAll("-+$", "");
        }
        return (base.isEmpty() ? "tai-lieu" : base) + suffix;
    }

    /** Làm sạch phần thân mô hình viết: bỏ khung ```, ảnh, liên kết, HTML; tiêu đề cấp 1 hạ xuống cấp 2. */
    public static String clean(String raw) {
        if (raw == null) return "";
        var text = FENCE_END.matcher(FENCE_START.matcher(raw.strip()).replaceFirst("")).replaceFirst("");
        text = SCRIPT.matcher(text).replaceAll("");
        text = IMAGE.matcher(text).replaceAll("$1");
        text = LINK.matcher(text).replaceAll("$1");
        text = REFERENCE_LINK.matcher(text).replaceAll("");
        text = AUTOLINK.matcher(text).replaceAll("");
        text = URL.matcher(text).replaceAll("");
        text = TAG.matcher(text).replaceAll("");
        // các mẫu trên không bắt được mọi biến thể (ngoặc lồng, \\], &#58;): phá hẳn cú pháp còn sót
        text = text.replace("![", "[");
        text = LINK_OPEN.matcher(text).replaceAll("] (");
        text = REFERENCE.matcher(text).replaceAll("] -");
        text = REFERENCE_USE.matcher(text).replaceAll("] [");
        text = H1.matcher(text).replaceAll("## ");
        return text.replaceAll("[ \\t]+(?=[.,;:!?。、])", "").replaceAll("[ \\t]{2,}", " ").strip();
    }

    /** Một trang của tài liệu: tiêu đề, nguồn, phần thân với số trang thành liên kết, liên kết về mục lục. */
    public static String page(String title, Long documentId, Integer pageCount, String body, Links links,
            AiLanguage language) {
        var name = escape(title);
        var source = links == Links.APP ? "[" + name + "](/documents/" + documentId + ")" : name;
        var pages = pageCount == null ? "" : " · " + count(pageCount, language);
        var content = body == null || body.isBlank()
                ? "_" + switch (language) {
                    case VI -> "Chưa tạo được trang này. Bấm “Cập nhật wiki” để thử lại.";
                    case EN -> "This page could not be written yet. Update the wiki to try again.";
                    case JA -> "このページはまだ作成できていません。Wikiを更新して再試行してください。";
                } + "_"
                : pageRefs(body, documentId, pageCount == null ? 0 : pageCount, links, language);
        return "# " + name + "\n\n> " + switch (language) {
                    case VI -> "Tài liệu gốc: ";
                    case EN -> "Source document: ";
                    case JA -> "元のドキュメント：";
                } + source + pages + "\n\n" + content + "\n\n---\n\n["
                + "← " + switch (language) {
                    case VI -> "Mục lục";
                    case EN -> "Index";
                    case JA -> "目次";
                } + "](" + target(INDEX_SLUG, links) + ")\n";
    }

    /** Trang mục lục, xếp theo tên (thứ tự chữ của ngôn ngữ AI), mỗi trang một dòng kèm câu mở đầu. */
    public static String index(List<Entry> entries, Links links, AiLanguage language) {
        var collator = Collator.getInstance(Locale.forLanguageTag(language.code()));
        var sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(Entry::title, collator));
        var lines = sorted.stream().map(e -> {
            var line = "- [" + escape(e.title()) + "](" + target(e.slug(), links) + ")";
            var blurb = e.body() == null ? "_" + switch (language) {
                case VI -> "chưa tạo được, sẽ thử lại ở lần cập nhật sau";
                case EN -> "could not be written yet, will be tried again at the next update";
                case JA -> "まだ作成できていません。次回の更新で再試行します";
            } + "_" : blurb(e.body());
            return blurb.isEmpty() ? line : line + " — " + blurb;
        }).collect(Collectors.joining("\n"));
        var intro = switch (language) {
            case VI -> sorted.isEmpty() ? "_Wiki chưa có trang nào._" : ", mỗi trang tổng hợp một tài liệu.";
            case EN -> sorted.isEmpty() ? "_The wiki has no pages yet._" : ", each covering one document.";
            case JA -> sorted.isEmpty() ? "_Wikiにはまだページがありません。_" : "。1ページにつき1つのドキュメントをまとめています。";
        };
        return "# " + indexTitle(language) + "\n\n" + (sorted.isEmpty() ? intro
                : count(sorted.size(), language) + intro + "\n\n" + lines)
                + "\n";
    }

    public static String indexTitle(AiLanguage language) {
        return switch (language) {
            case VI -> "Mục lục wiki";
            case EN -> "Wiki index";
            case JA -> "Wiki目次";
        };
    }

    private static String count(int pages, AiLanguage language) {
        return switch (language) {
            case VI -> pages + " trang";
            case EN -> pages + (pages == 1 ? " page" : " pages");
            case JA -> pages + "ページ";
        };
    }

    private static String target(String slug, Links links) {
        return links == Links.APP ? "/wiki/" + slug : slug + ".md";
    }

    private static String pageRefs(String body, Long documentId, int pageCount, Links links,
            AiLanguage language) {
        var out = new StringBuilder();
        var m = PAGE_REF.matcher(body);
        while (m.find()) {
            var parts = new ArrayList<String>();
            var r = RANGE.matcher(m.group(1) == null ? m.group(2) : m.group(1));
            while (r.find()) {
                int from = Integer.parseInt(r.group(1));
                int to = r.group(2) == null ? from : Integer.parseInt(r.group(2));
                if (from < 1 || from > pageCount || to < from || to > pageCount) continue;
                var label = from == to ? String.valueOf(from) : from + "–" + to;
                parts.add(links == Links.APP ? "[" + label + "](/documents/" + documentId + "?page=" + from + ")"
                        : label);
            }
            var replacement = parts.isEmpty() ? "" : switch (language) {
                case VI -> "(trang " + String.join(", ", parts) + ")";
                case EN -> "(p. " + String.join(", ", parts) + ")";
                case JA -> "(" + String.join(", ", parts) + "ページ)";
            };
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString().replaceAll("[ \\t]+(?=[.,;:!?。、])", "");
    }

    /** Đoạn văn đầu tiên không phải tiêu đề, bỏ số trang, tối đa {@value #MAX_BLURB} ký tự. */
    private static String blurb(String body) {
        for (var line : body.split("\\R")) {
            var text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) continue;
            text = PAGE_REF.matcher(text.replaceFirst("^[-*+]\\s+", "")).replaceAll("")
                    .replaceAll("[ \\t]+(?=[.,;:!?。、])", "").replaceAll("\\s{2,}", " ").strip();
            if (text.codePointCount(0, text.length()) > MAX_BLURB) {
                text = text.substring(0, text.offsetByCodePoints(0, MAX_BLURB)).strip() + "…";
            }
            return text;
        }
        return "";
    }

    private static String escape(String text) {
        return MARKDOWN_SPECIAL.matcher(text == null ? "" : text.replaceAll("\\s+", " ").strip()).replaceAll("\\\\$1");
    }
}
