package com.minimydocs.processing;

import static com.minimydocs.processing.WordFiles.docx;
import static com.minimydocs.processing.WordFiles.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.minimydocs.document.FileKind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OfficeConverterTest {

    @TempDir Path dir;
    final OfficeConverter converter = new OfficeConverter("", Duration.ofMinutes(2));

    private Path file(String name, byte[] bytes) throws IOException {
        return Files.write(dir.resolve(name), bytes);
    }

    private static String part(Path zip, String name) throws IOException {
        try (var z = new ZipFile(zip.toFile())) {
            return new String(z.getInputStream(z.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void catLienKetNgoaiTruSieuLienKet() throws Exception {
        var source = file("a.docx", docx(paragraph("x"),
                "<Relationship Id=\"rId2\" Type=\"http://x/image\" Target=\"file:///etc/passwd\" "
                        + "TargetMode=\"External\"/><Relationship Id=\"rId3\" Type=\"http://x/hyperlink\" "
                        + "Target=\"https://vd.vn\" TargetMode=\"External\"/>"));
        var target = dir.resolve("sach.docx");

        OfficeConverter.clean(source, target);

        var rels = part(target, "word/_rels/document.xml.rels");
        assertThat(rels).doesNotContain("passwd").contains("https://vd.vn");
        assertThat(part(target, "word/document.xml")).contains("<w:t>x</w:t>");
    }

    @Test
    void docxDatMatKhauBaoEncrypted() throws Exception {
        var source = file("a.docx", WordFiles.ole());

        assertThatThrownBy(() -> converter.toPdf(source, FileKind.DOCX))
                .isInstanceOfSatisfying(PdfProcessingException.class,
                        e -> assertThat(e.getFailure()).isEqualTo(PdfFailure.ENCRYPTED));
    }

    @Test
    void chuaCaiCongCuThiBaoRo() throws Exception {
        var source = file("a.docx", docx(paragraph("x")));
        var missing = new OfficeConverter(dir.resolve("khong-co-soffice").toString(), Duration.ofSeconds(5));

        assertThatThrownBy(() -> missing.toPdf(source, FileKind.DOCX))
                .isInstanceOfSatisfying(PdfProcessingException.class,
                        e -> assertThat(e.getFailure()).isEqualTo(PdfFailure.CONVERTER_UNAVAILABLE));
    }

    @Test
    void doiDocxThatSangPdfGiuDuocChuVaKhongKeoFileNgoaiVao() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");
        var secret = file("bi-mat.txt", "NOIDUNGBIMAT".getBytes(StandardCharsets.UTF_8));
        var field = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> INCLUDETEXT \""
                + secret.toUri() + "\" </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                + "<w:r><w:t>cho-cu</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";
        var source = file("a.docx", docx(paragraph("Tiếng Việt có dấu 日本語") + field));

        var pdf = converter.toPdf(source, FileKind.DOCX);
        try {
            var text = new PdfTextExtractor(300, 1_000_000).extract(pdf).pages().stream()
                    .map(PageText::text).reduce("", String::concat);
            assertThat(text).contains("Tiếng Việt").doesNotContain("NOIDUNGBIMAT");
        } finally {
            Files.deleteIfExists(pdf);
        }
    }

    @Test
    void chuVietKhongBiTachRoiSauKhiDoi() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");
        var sentence = "Bên muốn chấm dứt hợp đồng phải báo trước ít nhất 30 ngày. Nếu không báo trước thì mất tiền đặt cọc.";
        var run = "<w:p><w:r><w:rPr><w:rFonts w:ascii=\"Cambria\" w:hAnsi=\"Cambria\"/><w:sz w:val=\"22\"/></w:rPr><w:t>"
                + sentence + "</w:t></w:r></w:p>";

        var pdf = converter.toPdf(file("a.docx", docx(run)), FileKind.DOCX);
        try {
            var text = new PdfTextExtractor(300, 1_000_000).extract(pdf, true).pages().getFirst().text();
            assertThat(text.replaceAll("\\s+", " ")).contains(sentence);
        } finally {
            Files.deleteIfExists(pdf);
        }
    }
}
