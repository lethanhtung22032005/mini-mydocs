package com.minimydocs.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import org.junit.jupiter.api.Test;

class KeywordsTest {
    @Test
    void chiGiuChuVaSoBoTuLap() {
        assertThat(Keywords.of("Đặt cọc, ĐẶT cọc ở \"いくら\" +2026?")).isEqualTo("đặt cọc ở いくら 2026");
    }

    @Test
    void dauRoiGhepThanhDauLien() {
        assertThat(Keywords.of(Normalizer.normalize("đặt cọc", Normalizer.Form.NFD))).isEqualTo("đặt cọc");
    }

    @Test
    void khongConChuNaoThiRong() {
        assertThat(Keywords.of("+-\"* ? 🎉")).isEmpty();
    }

    /** Thời gian truy vấn tăng theo số cặp ký tự nên câu hỏi dài chỉ lấy phần đầu. */
    @Test
    void cauHoiDaiChiLayPhanDau() {
        var question = new StringBuilder();
        for (int i = 100; i < 300; i++) question.append(i).append(' ');
        assertThat(Keywords.of(question.toString())).hasSize(Keywords.MAX_LENGTH).startsWith("100 101 ");
        assertThat(Keywords.of("𠮷".repeat(300)).codePointCount(0, 2 * Keywords.MAX_LENGTH))
                .isEqualTo(Keywords.MAX_LENGTH);
    }
}
