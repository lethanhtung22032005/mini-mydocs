package com.minimydocs.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfTextExtractorTest {

    @TempDir Path dir;
    final PdfTextExtractor extractor = new PdfTextExtractor(300, 1_000_000);

    /** PDF mỗi trang một dòng chữ; chuỗi rỗng tạo trang trắng. */
    private Path pdf(String... pagesText) throws IOException {
        return build(null, pagesText);
    }

    private Path encrypted(String ownerPassword, String... pagesText) throws IOException {
        return build(ownerPassword, pagesText);
    }

    private Path build(String ownerPassword, String... pagesText) throws IOException {
        try (var doc = new PDDocument()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (var text : pagesText) {
                var page = new PDPage();
                doc.addPage(page);
                if (!text.isEmpty()) {
                    try (var content = new PDPageContentStream(doc, page)) {
                        content.beginText();
                        content.setFont(font, 12);
                        content.newLineAtOffset(50, 700);
                        content.showText(text);
                        content.endText();
                    }
                }
            }
            if (ownerPassword != null) {
                var policy = new StandardProtectionPolicy(ownerPassword, "user-secret", new AccessPermission());
                policy.setEncryptionKeyLength(128);
                doc.protect(policy);
            }
            var file = Files.createTempFile(dir, "t", ".pdf");
            doc.save(file.toFile());
            return file;
        }
    }

    private static void assertFailure(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, PdfFailure failure) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PdfProcessingException.class,
                e -> assertThat(e.getFailure()).isEqualTo(failure));
    }

    @Test
    void trichTungTrangDungSoTrangBatDauTuMot() throws Exception {
        var result = extractor.extract(pdf("Alpha one", "Beta two", "Gamma three"));

        assertThat(result.pageCount()).isEqualTo(3);
        assertThat(result.pages()).extracting(PageText::pageNumber).containsExactly(1, 2, 3);
        assertThat(result.pages().get(0).text()).contains("Alpha one").doesNotContain("Beta");
        assertThat(result.pages().get(1).text()).contains("Beta two").doesNotContain("Alpha").doesNotContain("Gamma");
        assertThat(result.pages().get(2).text()).contains("Gamma three");
    }

    @Test
    void trangTrangVanCoMatVoiVanBanRongVaKhongLamLechSoTrang() throws Exception {
        var result = extractor.extract(pdf("Truoc", "", "Sau"));

        assertThat(result.pageCount()).isEqualTo(3);
        assertThat(result.pages().get(1).text().strip()).isEmpty();
        assertThat(result.pages().get(2).pageNumber()).isEqualTo(3);
        assertThat(result.pages().get(2).text()).contains("Sau");
    }

    @Test
    void khongCoLopChuBaoNoTextLayer() throws Exception {
        assertFailure(() -> extractor.extract(pdf("", "", "")), PdfFailure.NO_TEXT_LAYER);
    }

    @Test
    void pdfMaHoaBaoEncrypted() throws Exception {
        assertFailure(() -> extractor.extract(encrypted("owner", "Bi mat")), PdfFailure.ENCRYPTED);
    }

    @Test
    void fileHongBaoCorrupt() throws Exception {
        var junk = Files.write(dir.resolve("junk.pdf"), "%PDF-1.4 day khong phai pdf that".getBytes(StandardCharsets.US_ASCII));
        var truncated = pdf("Mot", "Hai");
        Files.write(truncated, java.util.Arrays.copyOf(Files.readAllBytes(truncated), 150));
        var empty = Files.write(dir.resolve("empty.pdf"), new byte[0]);

        assertFailure(() -> extractor.extract(junk), PdfFailure.CORRUPT);
        assertFailure(() -> extractor.extract(truncated), PdfFailure.CORRUPT);
        assertFailure(() -> extractor.extract(empty), PdfFailure.CORRUPT);
    }

    @Test
    void fileKhongTonTaiBaoCorruptKhongLoDuongDan() {
        var missing = dir.resolve("khong-co.pdf");

        assertThatThrownBy(() -> extractor.extract(missing)).isInstanceOfSatisfying(PdfProcessingException.class,
                e -> assertThat(e.getMessage()).doesNotContain(dir.toString()));
    }

    @Test
    void quaGioiHanTrangBaoTooManyPagesVaKhongTrichXuat() throws Exception {
        var small = new PdfTextExtractor(2, 1_000_000);

        assertFailure(() -> small.extract(pdf("a", "b", "c")), PdfFailure.TOO_MANY_PAGES);
        assertThat(small.extract(pdf("a", "b")).pageCount()).isEqualTo(2);
    }

    @Test
    void thongDiepLoiKhongChuaNoiDungTaiLieu() throws Exception {
        var secret = "NOIDUNGBIMAT";

        assertThatThrownBy(() -> extractor.extract(encrypted("owner", secret)))
                .satisfies(e -> assertThat(e.toString()).doesNotContain(secret));
    }

    @Test
    void tongLuongChuVuotGioiHanBaoTooMuchTextThayVaGiuHetTrongBoNho() throws Exception {
        var limited = new PdfTextExtractor(300, 100);
        var longLine = "x".repeat(60);

        assertFailure(() -> limited.extract(pdf(longLine, longLine)), PdfFailure.TOO_MUCH_TEXT);
        assertThat(limited.extract(pdf(longLine)).pageCount()).isEqualTo(1);
    }

    @Test
    void pdfChiCoMatKhauChuSoHuuVanBiTuChoiLaEncrypted() throws Exception {
        // Quyết định nghiệp vụ: mọi PDF mã hóa đều bị từ chối (T032: "PDF scan, mã hóa hoặc hỏng")
        var ownerOnly = Files.createTempFile(dir, "o", ".pdf");
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            var policy = new StandardProtectionPolicy("owner", "", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            doc.protect(policy);
            doc.save(ownerOnly.toFile());
        }

        assertFailure(() -> extractor.extract(ownerOnly), PdfFailure.ENCRYPTED);
    }

    @Test
    void fileKhongTonTaiBaoDungLoaiCorrupt() {
        assertFailure(() -> extractor.extract(dir.resolve("khong-co.pdf")), PdfFailure.CORRUPT);
    }
}
