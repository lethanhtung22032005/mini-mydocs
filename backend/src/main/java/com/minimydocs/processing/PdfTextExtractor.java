package com.minimydocs.processing;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Trích văn bản theo trang bằng PDFBox (FR-PRO-01). Chỉ đọc PDF có lớp chữ: PDF mã hóa, hỏng, quá số trang
 * hoặc không có chữ nào (PDF scan) bị từ chối bằng {@link PdfProcessingException}.
 */
@Component
public class PdfTextExtractor {

    private final int maxPages;

    public PdfTextExtractor(@Value("${app.pdf.max-pages:300}") int maxPages) {
        this.maxPages = maxPages;
    }

    public ExtractedPdf extract(Path file) {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            if (document.isEncrypted()) {
                throw new PdfProcessingException(PdfFailure.ENCRYPTED);
            }
            var pageCount = document.getNumberOfPages();
            if (pageCount > maxPages) {
                throw new PdfProcessingException(PdfFailure.TOO_MANY_PAGES);
            }
            var stripper = new PDFTextStripper();
            var pages = new ArrayList<PageText>(pageCount);
            var hasText = false;
            for (var page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                var text = stripper.getText(document);
                hasText |= !text.isBlank();
                pages.add(new PageText(page, text));
            }
            if (!hasText) {
                throw new PdfProcessingException(PdfFailure.NO_TEXT_LAYER);
            }
            return new ExtractedPdf(pageCount, pages);
        } catch (InvalidPasswordException e) {
            throw new PdfProcessingException(PdfFailure.ENCRYPTED);
        } catch (IOException | RuntimeException e) {
            if (e instanceof PdfProcessingException known) {
                throw known;
            }
            // Không đưa message gốc (có thể chứa đường dẫn) vào lỗi trả ra
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }
}
