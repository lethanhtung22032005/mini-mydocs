package com.minimydocs.processing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PageTextsTest {

    @Test
    void ghepLaiChunkCuaMotTrangKhongLapDoanChongLan() {
        var text = new StringBuilder();
        for (int i = 1; i <= 300; i++) text.append("Câu số ").append(i).append(" nói về dữ liệu. ");
        var page = text.toString().strip();
        var chunks = new Chunker().split(List.of(new PageText(1, page), new PageText(2, "Trang hai.")));
        assertThat(chunks.size()).isGreaterThan(3);

        var merged = PageTexts.merge(chunks.stream().map(c -> new PageText(c.pageNumber(), c.content())).toList());

        assertThat(merged).extracting(PageText::pageNumber).containsExactly(1, 2);
        assertThat(merged.get(0).text().replaceAll("\\s+", " ")).isEqualTo(page);
        assertThat(merged.get(1).text()).isEqualTo("Trang hai.");
    }

    @Test
    void chuLapDeuKhongBiCatQuaDoChongLan() {
        var before = "Đầu trang. " + "mục | số | ".repeat(60);
        var after = "mục | số | ".repeat(60) + "Cuối trang.";
        var merged = PageTexts.merge(List.of(new PageText(1, before), new PageText(1, after)));
        assertThat(merged.getFirst().text().length())
                .isGreaterThanOrEqualTo(before.length() + after.length() - Chunker.OVERLAP_CHARS);
    }

    @Test
    void khongCatKhiHaiDoanChiTrungVaiKyTu() {
        var merged = PageTexts.merge(List.of(new PageText(1, "một hai ba"), new PageText(1, "ba bốn")));
        assertThat(merged.getFirst().text()).isEqualTo("một hai ba\nba bốn");
    }
}
