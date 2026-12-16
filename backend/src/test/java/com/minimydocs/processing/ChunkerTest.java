package com.minimydocs.processing;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ChunkerTest {

    private final Chunker chunker = new Chunker();

    private static PageText trang(int so, String text) {
        return new PageText(so, text);
    }

    private List<String> noiDung(PageText... pages) {
        return chunker.split(List.of(pages)).stream().map(TextChunk::content).toList();
    }

    private static String cau(int n) {
        var sb = new StringBuilder();
        for (int i = 1; i <= n; i++) sb.append("Câu số ").append(i).append(" nói về cơ sở dữ liệu quan hệ. ");
        return sb.toString();
    }

    @Test
    void gopKhoangTrangThuaVaBoKyTuDieuKhien() {
        assertThat(noiDung(trang(1, "  Xin \t  chào\u00a0\u0000  bạn  \r\n\r\n\r\n  dòng   hai \n")))
                .containsExactly("Xin chào bạn\ndòng hai");
    }

    @Test
    void chuanHoaUnicodeNfc() {
        String tach = Normalizer.normalize("Tiếng Việt", Normalizer.Form.NFD);
        assertThat(noiDung(trang(1, tach))).containsExactly("Tiếng Việt");
    }

    @Test
    void boSurrogateLe() {
        assertThat(noiDung(trang(1, "a\uD800b 😀"))).containsExactly("ab 😀");
    }

    @Test
    void chunkKhongVatQuaTrangVaDanhSoLienTuc() {
        var chunks = chunker.split(List.of(trang(1, "Trang một."), trang(2, "   "), trang(3, "Trang ba.")));
        assertThat(chunks).extracting(TextChunk::pageNumber).containsExactly(1, 3);
        assertThat(chunks).extracting(TextChunk::chunkIndex).containsExactly(0, 1);
        assertThat(chunks).extracting(TextChunk::tokenCount).containsExactly(3, 3);
    }

    @Test
    void trangDaiDuocChiaCoChongLanVaKhongMatChu() {
        String text = cau(200).strip();
        var chunks = chunker.split(List.of(trang(7, text)));

        assertThat(chunks).hasSizeGreaterThan(2).allSatisfy(c -> {
            assertThat(c.pageNumber()).isEqualTo(7);
            assertThat(c.content().length()).isLessThanOrEqualTo(Chunker.MAX_CHARS);
            assertThat(c.tokenCount()).isBetween(1, 600);
        });
        // cắt ở cuối câu, chunk sau lặp lại phần cuối chunk trước và không bắt đầu giữa từ
        for (int i = 1; i < chunks.size(); i++) {
            String truoc = chunks.get(i - 1).content();
            String sau = chunks.get(i).content();
            assertThat(truoc).endsWith(".");
            assertThat(truoc).contains(sau.substring(0, 100));
            assertThat(text).contains(" " + sau.substring(0, 20));
        }
        IntStream.rangeClosed(1, 200).forEach(n ->
                assertThat(chunks).anyMatch(c -> c.content().contains("Câu số " + n + " nói")));
    }

    @Test
    void chuoiDaiKhongCoKhoangTrangVanBiCatMaKhongXeCapSurrogate() {
        var chunks = chunker.split(List.of(trang(1, "x" + "😀".repeat(5000))));
        assertThat(chunks).hasSizeGreaterThan(3).allSatisfy(c -> {
            assertThat(c.content().length()).isLessThanOrEqualTo(Chunker.MAX_CHARS);
            assertThat(c.content().codePoints()).allMatch(cp -> cp == 'x' || cp == 0x1F600);
        });
    }

    @Test
    void boHeaderFooterLapLai() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 4; i++) {
            pages.add(trang(i, "Giáo trình CSDL\nNội dung riêng " + "abcd".charAt(i - 1) + "\nTrang " + i + " / 4"));
        }
        assertThat(chunker.split(pages)).extracting(TextChunk::content)
                .containsExactly("Nội dung riêng a", "Nội dung riêng b", "Nội dung riêng c", "Nội dung riêng d");
    }

    @Test
    void khongBoDongDauChiKhacSo() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 4; i++) pages.add(trang(i, "Chương " + i + "\nNội dung " + "abcd".charAt(i - 1)));
        assertThat(chunker.split(pages)).extracting(TextChunk::content).first().isEqualTo("Chương 1\nNội dung a");
    }

    @Test
    void taiLieuItTrangKhongBoDongLap() {
        assertThat(noiDung(trang(1, "Tiêu đề\nmột"), trang(2, "Tiêu đề\nhai")))
                .containsExactly("Tiêu đề\nmột", "Tiêu đề\nhai");
    }

    @Test
    void khongXoaSoLieuOCuoiTrang() {
        assertThat(noiDung(trang(1, "Doanh thu\nNăm nay\nTổng cộng\n1500"),
                trang(2, "Chi phí\nNăm nay\nTổng cộng\n900"),
                trang(3, "Lợi nhuận\nNăm nay\nTổng cộng\n600")))
                .allSatisfy(c -> assertThat(c).containsPattern("\\d{3,4}$"));
    }

    @Test
    void boSoTrangTranKhiTangTheoTrang() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 4; i++) pages.add(trang(i, "Nội dung " + "abcd".charAt(i - 1) + "\nthêm\n" + (i + 10)));
        assertThat(chunker.split(pages)).extracting(TextChunk::content).first().isEqualTo("Nội dung a\nthêm");
    }

    @Test
    void khongCheSoTrangNamGiuaCau() {
        assertThat(noiDung(trang(1, "Mục A\nchi tiết\nXem trang 5"), trang(2, "Mục B\nchi tiết hơn\nXem trang 9"),
                trang(3, "Mục C\nchi tiết nữa\nXem trang 12")))
                .allSatisfy(c -> assertThat(c).contains("Xem trang"));
    }

    @Test
    void boFooterCoTenVaSoTrang() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 3; i++) pages.add(trang(i, "Ý " + "abc".charAt(i - 1) + "\nthêm\nCSDL - Trang " + i));
        assertThat(chunker.split(pages)).extracting(TextChunk::content).first().isEqualTo("Ý a\nthêm");
    }

    @Test
    void cacTrangNganGiongNhauKhongBienMat() {
        assertThat(noiDung(trang(1, "Phiếu A\nnội dung"), trang(2, "Phiếu A\nnội dung"), trang(3, "Phiếu A\nnội dung")))
                .hasSize(3);
    }

    @Test
    void khongBoDongChiCoDauNgoac() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 3; i++) pages.add(trang(i, "int f" + "abc".charAt(i - 1) + "() {\nreturn;\n}"));
        assertThat(chunker.split(pages)).extracting(TextChunk::content).allSatisfy(c -> assertThat(c).endsWith("}"));
    }

    @Test
    @Timeout(5)
    void chuoiDauToHopRatDaiKhongLamTreo() {
        assertThat(chunker.split(List.of(trang(1, "a" + "\u0301\u0323".repeat(400_000)))))
                .singleElement().satisfies(c -> assertThat(c.content().length()).isLessThanOrEqualTo(31));
    }

    @Test
    void noiTuBiNgatDong() {
        assertThat(noiDung(trang(1, "data infor-\nmation system\nA-\nZ và -\nkhác")))
                .containsExactly("data information\nsystem\nA-\nZ và -\nkhác");
    }

    @Test
    void boHeaderLapTrenMotNuaSoTrang() {
        var pages = new ArrayList<PageText>();
        for (int i = 1; i <= 6; i++) {
            pages.add(trang(i, (i <= 3 ? "Đại học ABC" : "Mở đầu " + "abcdef".charAt(i - 1)) + "\nthân\ncuối " + "abcdef".charAt(i - 1)));
        }
        assertThat(chunker.split(pages)).extracting(TextChunk::content).noneMatch(c -> c.contains("Đại học ABC"));
    }
}
