package com.minimydocs.wiki;

import static org.assertj.core.api.Assertions.assertThat;

import com.minimydocs.ai.AiLanguage;
import com.minimydocs.wiki.WikiMarkdown.Entry;
import com.minimydocs.wiki.WikiMarkdown.Links;
import java.util.List;
import org.junit.jupiter.api.Test;

class WikiMarkdownTest {

    @Test
    void slugBoDauVaKetThucBangIdTaiLieu() {
        assertThat(WikiMarkdown.slug("Hợp đồng thuê nhà – Đà Nẵng!", 12)).isEqualTo("hop-dong-thue-nha-da-nang-12");
        assertThat(WikiMarkdown.slug("😀 ***", 7)).isEqualTo("tai-lieu-7");
        assertThat(WikiMarkdown.slug("a".repeat(200), 3)).hasSizeLessThanOrEqualTo(80).endsWith("-3");
        assertThat(WikiMarkdown.slug("x", 5)).isNotEqualTo(WikiMarkdown.INDEX_SLUG);
    }

    @Test
    void lamSachBoAnhLienKetHtmlVaTieuDeCap1() {
        var raw = """
                ```markdown
                # Tiêu đề tự đặt
                ## Tổng quan
                Xem ![ảnh](http://x/y.png) và [trang web](https://evil.example) <script>alert(1)</script> <https://a.b>.
                Biểu thức a < b vẫn giữ.
                ```""";

        var clean = WikiMarkdown.clean(raw);

        assertThat(clean).doesNotContain("```", "http", "<script>", "](").contains("Xem ảnh và trang web");
        assertThat(clean).contains("## Tiêu đề tự đặt").doesNotContainPattern("(?m)^# ");
        assertThat(clean).contains("a < b");
    }

    @Test
    void soTrangThanhLienKetTrongAppVaBoSoTrangKhongTonTai() {
        var body = "## Tổng quan\nGiá thuê 5 triệu (trang 3). Đặt cọc (trang 2, 99). Phụ lục (Trang 4–5). Sai (trang 0).";

        var app = WikiMarkdown.page("Hợp đồng", 12L, 5, body, Links.APP, AiLanguage.VI);

        assertThat(app).startsWith("# Hợp đồng\n");
        assertThat(app).contains("[Hợp đồng](/documents/12)");
        assertThat(app).contains("(trang [3](/documents/12?page=3))");
        assertThat(app).contains("(trang [2](/documents/12?page=2))");
        assertThat(app).contains("(trang [4–5](/documents/12?page=4))");
        assertThat(app).doesNotContain("99", "(trang 0)");
        assertThat(app).contains("](/wiki/" + WikiMarkdown.INDEX_SLUG + ")");

        var file = WikiMarkdown.page("Hợp đồng", 12L, 5, body, Links.FILE, AiLanguage.VI);
        assertThat(file).contains("(trang 3)").contains("(trang 2)").doesNotContain("/documents/", "99");
        assertThat(file).contains("](" + WikiMarkdown.INDEX_SLUG + ".md)");
    }

    @Test
    void soTrangQuaDaiKhongLamHongTrang() {
        var app = WikiMarkdown.page("A", 1L, 5, "## X\nMã (trang 99999999999) và (trang 2–99999999999).", Links.APP, AiLanguage.VI);
        assertThat(app).contains("## X").doesNotContain("/documents/1?page=9");
    }

    @Test
    void anhVaLienKetNguyHiemKhongLotQuaKhiLamSach() {
        var attacks = java.util.List.of(
                "![x\\]](https&#58;//evil.com/p.png?d=SECRET)",
                "![a [b] c](//evil.com/x.png)",
                "[bấm [đây]](HTTPS&#x3a;//evil.com/?q=1)",
                "Xem www.evil.com/?d=secret nhé",
                "[a]: //evil.com/x\n[a [b]]: https&#58;//evil.com\n![ảnh][a]",
                "<img src=x onerror=alert(1)> &lt;b&gt;");
        for (var attack : attacks) {
            var clean = WikiMarkdown.clean("## A\n" + attack);
            assertThat(clean).as(attack).doesNotContainPattern("\\]\\(").doesNotContainPattern("(?m)\\]:")
                    .doesNotContainPattern("!\\[").doesNotContainIgnoringCase("www.evil").doesNotContain("<img");
        }
        assertThat(WikiMarkdown.clean("## A\nGiá [trang 3] là 5 (trang 3).")).contains("[trang 3]", "(trang 3)");
    }

    @Test
    void tieuDeCoKyTuMarkdownDuocThoat() {
        var app = WikiMarkdown.page("[a](http://x) *b*", 1L, 1, "## X\ny", Links.APP, AiLanguage.VI);
        assertThat(app).doesNotContainPattern("(?<!\\\\)\\]\\(http").contains("\\[a\\]");
    }

    @Test
    void mucLucLienKetMoiTrangVaGhiTrangChuaSinhDuoc() {
        var entries = List.of(
                new Entry("Bảng giá", "bang-gia-2", "## Tổng quan\nBảng giá dịch vụ năm 2026 (trang 1).\n## Khác\nz"),
                new Entry("Ảnh hợp đồng", "anh-hop-dong-3", null));

        var app = WikiMarkdown.index(entries, Links.APP, AiLanguage.VI);
        var file = WikiMarkdown.index(entries, Links.FILE, AiLanguage.VI);

        assertThat(app).startsWith("# ").contains("[Bảng giá](/wiki/bang-gia-2)")
                .contains("Bảng giá dịch vụ năm 2026").doesNotContain("(trang 1)");
        assertThat(app).contains("[Ảnh hợp đồng](/wiki/anh-hop-dong-3)").contains("chưa tạo được");
        assertThat(app.indexOf("Ảnh hợp đồng")).isLessThan(app.indexOf("Bảng giá"));
        assertThat(file).contains("[Bảng giá](bang-gia-2.md)");
    }

    @Test
    void khungTrangTheoNgonNguAi() {
        var body = "## 概要\n賃料は500万ドン（trang 3）。敷金（2、99ページ）。(trang 4–5)";
        var ja = WikiMarkdown.page("A", 12L, 5, body, Links.APP, AiLanguage.JA);
        assertThat(ja).contains("([3](/documents/12?page=3)ページ)", "([2](/documents/12?page=2)ページ)",
                "([4–5](/documents/12?page=4)ページ)", "元のドキュメント", "5ページ", "目次").doesNotContain("trang", "99");

        var en = WikiMarkdown.page("A", 12L, 5, "## Overview\nRent (trang 3).", Links.FILE, AiLanguage.EN);
        assertThat(en).contains("Rent (p. 3).", "> Source document: A · 5 pages", "Index").doesNotContain("trang");
        assertThat(WikiMarkdown.page("A", 1L, 1, "x", Links.FILE, AiLanguage.EN)).contains("· 1 page\n");
        assertThat(WikiMarkdown.page("A", 1L, 1, null, Links.FILE, AiLanguage.JA)).doesNotContain("Cập nhật");
    }

    @Test
    void mucLucTheoNgonNguAi() {
        var entries = List.of(new Entry("A", "a-1", "## 概要\n要点です （3ページ）。"), new Entry("B", "b-2", null));
        assertThat(WikiMarkdown.index(entries, Links.FILE, AiLanguage.JA)).startsWith("# Wiki目次\n")
                .contains("2ページ", "要点です。").doesNotContain("trang", "chưa");
        assertThat(WikiMarkdown.index(entries, Links.FILE, AiLanguage.EN)).startsWith("# Wiki index\n")
                .contains("2 pages").doesNotContain("trang", "chưa");
        assertThat(WikiMarkdown.index(List.of(), Links.FILE, AiLanguage.JA)).doesNotContain("Wiki chưa");
    }

    @Test
    void boUrlKhongNuotChuNhatDungLien() {
        assertThat(WikiMarkdown.clean("公式サイト（https://example.com/a?b=1）を参照。賃料は500万ドン（trang 3）。"))
                .isEqualTo("公式サイト（）を参照。賃料は500万ドン（trang 3）。");
        assertThat(WikiMarkdown.clean("問い合わせはwww.example.comへ。敷金（trang 2）。")).contains("敷金（trang 2）")
                .doesNotContain("example");
    }

    @Test
    void soTrangSauNgoacVuongKhongThanhLienKet() {
        for (var links : Links.values()) {
            assertThat(WikiMarkdown.page("A", 1L, 5, WikiMarkdown.clean("## X\n[甲]（3ページ）と[乙]（trang 2）"), links,
                    AiLanguage.JA)).contains("[甲] (", "[乙] (").doesNotContain("[甲](", "[乙](");
        }
    }

    @Test
    void cacDangGhiSoTrangTiengNhat() {
        var dangs = java.util.Map.of("（trang 3〜5）", "(3–5ページ)", "（3～5ページ）", "(3–5ページ)", "（3ページ、5ページ）", "(3, 5ページ)",
                "（trang 3、trang 5）", "(3, 5ページ)", "（trang 3，5）", "(3, 5ページ)", "（trang 3・5）", "(3, 5ページ)", "（第3ページ）",
                "(3ページ)", "（ページ3）", "(3ページ)", "（3頁）", "(3ページ)", "（３ページ）", "(3ページ)");
        dangs.forEach((viet, ra) -> assertThat(WikiMarkdown.page("A", 1L, 9, "x" + viet, Links.FILE, AiLanguage.JA))
                .as(viet).contains("\nx" + ra + "\n"));
    }

    @Test
    void doDaiTaiLieuKhacKhongBiCoiLaSoTrang() {
        assertThat(WikiMarkdown.page("A", 1L, 50, "付録（120ページ）あり", Links.APP, AiLanguage.JA)).contains("付録（120ページ）あり");
        assertThat(WikiMarkdown.page("A", 1L, 50, "Sách (12ページ) x", Links.APP, AiLanguage.VI)).contains("Sách (12ページ) x");
        assertThat(WikiMarkdown.page("A", 1L, 5, "敷金 (trang 99)。", Links.APP, AiLanguage.JA)).contains("敷金。");
    }

    @Test
    @org.junit.jupiter.api.Timeout(10)
    void chuoiRatDaiKhongTranStackVaKhongCham() {
        var numbers = "1,".repeat(20_000) + "1";
        assertThat(WikiMarkdown.page("A", 1L, 5, "(trang " + numbers + ") (" + numbers + ")", Links.APP, AiLanguage.JA))
                .contains("1,1");
        assertThat(WikiMarkdown.clean("a" + " ".repeat(200_000) + "b")).isEqualTo("a b");
    }
}
