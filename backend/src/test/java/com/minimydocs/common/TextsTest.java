package com.minimydocs.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextsTest {

    @Test
    void boKyTuVoHinhVaCatKhoangTrangUnicode() {
        assertThat(Texts.clean("\u00a0\u3000 Hợp\u200b đồng\u00a0\u0000\ud800 \ufeff")).isEqualTo("Hợp đồng");
        assertThat(Texts.clean("\u200b\u200d\u00a0\u3000")).isEmpty();
        assertThat(Texts.clean(null)).isNull();
    }

    @Test
    void chuoiKhongCoKyTuNaoNhinThayLaRong() {
        for (var invisible : new String[] {"\u200d \u200d", "\u3164", "\ufe0f", "\u2800 \u2800", "\u115f\u1160\uffa0"}) {
            assertThat(Texts.clean(invisible)).as(invisible).isEmpty();
        }
        assertThat(Texts.clean("❤\ufe0f")).isEqualTo("❤\ufe0f");
        assertThat(Texts.clean("?")).isEqualTo("?");
    }

    @Test
    void giuXuongDongVaEmojiGhep() {
        var family = "👨\u200d👩\u200d👧";
        assertThat(Texts.clean("a\n\tb " + family)).isEqualTo("a\n\tb " + family);
    }
}
