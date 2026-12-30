package com.minimydocs.processing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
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

    private static final float CONVERTED_TOLERANCE = 1.5f;

    private final int maxPages;
    private final long maxChars;

    /**
     * @param maxChars tổng số ký tự tối đa của cả tài liệu: chặn PDF nén (bomb) nhỏ nhưng bung ra rất lớn
     */
    public PdfTextExtractor(@Value("${app.pdf.max-pages:300}") int maxPages,
            @Value("${app.pdf.max-chars:20000000}") long maxChars) {
        this.maxPages = maxPages;
        this.maxChars = maxChars;
    }

    /** Số trang của PDF đã đọc được bằng {@link #extract}. */
    int countPages(Path file) {
        try (var document = Loader.loadPDF(file.toFile(), "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
            return document.getNumberOfPages();
        } catch (IOException | RuntimeException e) {
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }

    /**
     * Bản tạm đã gộp ô biểu mẫu, chữ ký số vào trang, vì OCRmyPDF từ chối PDF còn biểu mẫu. Trả null nếu file không có
     * biểu mẫu; người gọi xóa file tạm.
     */
    Path withoutForm(Path file) {
        try (var document = Loader.loadPDF(file.toFile(), "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
            var form = document.getDocumentCatalog().getAcroForm(null);
            if (form == null) return null;
            try {
                form.flatten();
            } catch (IOException | RuntimeException e) {
                // ô hỏng thì thôi: mất hình của ô còn hơn không đọc được cả tài liệu
            }
            document.getDocumentCatalog().setAcroForm(null);
            var result = Files.createTempFile("mydocs-", ".pdf");
            document.save(result.toFile());
            return result;
        } catch (IOException | RuntimeException e) {
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }

    public ExtractedPdf extract(Path file) {
        return extract(file, false);
    }

    /**
     * @param converted PDF do LibreOffice đổi từ Word: đã có sẵn ký tự khoảng trắng, còn vị trí chữ có khe nhỏ
     *        khiến mặc định của PDFBox tách rời chữ tiếng Việt ("chấ m dứ t"), nên nới ngưỡng suy đoán khoảng trắng
     */
    public ExtractedPdf extract(Path file, boolean converted) {
        // Luồng nội dung giải nén ghi ra file tạm, không giữ hết trong heap
        try (PDDocument document = Loader.loadPDF(file.toFile(), "", null, null,
                IOUtils.createTempFileOnlyStreamCache())) {
            if (document.isEncrypted()) {
                throw new PdfProcessingException(PdfFailure.ENCRYPTED);
            }
            var pageCount = document.getNumberOfPages();
            if (pageCount > maxPages) {
                throw new PdfProcessingException(PdfFailure.TOO_MANY_PAGES);
            }
            var stripper = new PDFTextStripper();
            if (converted) {
                stripper.setSpacingTolerance(CONVERTED_TOLERANCE);
                stripper.setAverageCharTolerance(CONVERTED_TOLERANCE);
            }
            var pages = new ArrayList<PageText>(pageCount);
            var hasText = false;
            long totalChars = 0;
            for (var page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                var text = stripper.getText(document);
                totalChars += text.length();
                if (totalChars > maxChars) {
                    throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                }
                hasText |= !text.isBlank();
                pages.add(new PageText(page, text));
            }
            if (!hasText) {
                throw new PdfProcessingException(PdfFailure.NO_TEXT_LAYER);
            }
            return new ExtractedPdf(pageCount, pages);
        } catch (PdfProcessingException e) {
            throw e;
        } catch (InvalidPasswordException e) {
            throw new PdfProcessingException(PdfFailure.ENCRYPTED);
        } catch (OutOfMemoryError | StackOverflowError e) {
            // PDF dựng để làm cạn bộ nhớ/ngăn xếp: từ chối thay vì để lỗi trôi lên luồng nền
            throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
        } catch (IOException | RuntimeException e) {
            // Không đưa message gốc (có thể chứa đường dẫn) vào lỗi trả ra
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }
}
