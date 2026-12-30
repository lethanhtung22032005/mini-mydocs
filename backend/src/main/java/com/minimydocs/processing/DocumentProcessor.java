package com.minimydocs.processing;

import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.EmbeddingService;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.document.FileKind;
import com.minimydocs.document.StorageService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Pipeline xử lý PDF chạy nền: trích chữ → chia chunk → embedding → READY, hoặc FAILED kèm mã lỗi. Chunk và trạng thái ghi trong
 * cùng một transaction có khóa dòng tài liệu, nên không để lại chunk dở dang và dừng êm nếu tài liệu đã bị xóa.
 * Log chỉ ghi id tài liệu và loại lỗi, không ghi nội dung.
 */
@Slf4j
@Component
public class DocumentProcessor {
    private static final long STALE_MINUTES = 15;
    private static final int MIN_CHARS_PER_PAGE = 50;
    /** Nhận dạng chữ chậm: bản scan dài hơn sẽ giữ luồng xử lý của người khác quá lâu (FR-PRC-09). */
    private static final int MAX_OCR_PAGES = 50;
    private static final String CJK = "[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー、。・「」（）]";
    private static final Pattern CJK_GAP = Pattern.compile("(?<=" + CJK + ")[ \\t\u3000]+(?=" + CJK + ")");

    private final DocumentRepository documents;
    private final UserRepository users;
    private final DocumentChunkRepository chunks;
    private final StorageService storage;
    private final PdfTextExtractor extractor;
    private final OfficeConverter converter;
    private final Chunker chunker;
    private final ChunkStore store;
    private final EmbeddingService embeddings;
    private final TransactionTemplate transaction;
    private final TaskExecutor executor;
    private final TaskExecutor ocrExecutor;
    private final boolean autoStart;
    /** Số tác vụ đang chờ hoặc đang chạy của từng tài liệu trong tiến trình này: còn thì không coi là kẹt. */
    private final Map<Long, Integer> active = new ConcurrentHashMap<>();

    DocumentProcessor(UserRepository users, DocumentRepository documents, DocumentChunkRepository chunks, StorageService storage,
            PdfTextExtractor extractor, Chunker chunker, ChunkStore store, PlatformTransactionManager transactionManager, EmbeddingService embeddings,
            @Qualifier("processingExecutor") TaskExecutor executor, @Qualifier("ocrExecutor") TaskExecutor ocrExecutor,
            @Value("${app.processing.auto-start:true}") boolean autoStart, OfficeConverter converter) {
        this.users = users;
        this.documents = documents;
        this.chunks = chunks;
        this.storage = storage;
        this.extractor = extractor;
        this.converter = converter;
        this.chunker = chunker;
        this.store = store;
        this.embeddings = embeddings;
        // READ_COMMITTED: không khóa khoảng trống chỉ mục chunk, kẻo hai tài liệu ghi song song bị deadlock
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.executor = executor;
        this.ocrExecutor = ocrExecutor;
        this.autoStart = autoStart;
    }

    /** Tài liệu vừa tải lên (UPLOADED). */
    public void submitNew(long id) {
        submit(id, () -> processNew(id));
    }

    /** Tài liệu đã được chuyển sang PROCESSING (xử lý lại). */
    public void submitClaimed(long id) {
        submit(id, () -> processClaimed(id));
    }

    private void submit(long id, Runnable job) {
        if (autoStart) execute(executor, id, job);
    }

    private void execute(TaskExecutor pool, long id, Runnable job) {
        active.merge(id, 1, Integer::sum);
        pool.execute(() -> {
            try {
                job.run();
            } finally {
                active.computeIfPresent(id, (key, jobs) -> jobs == 1 ? null : jobs - 1);
            }
        });
    }

    void processNew(long id) {
        try {
            var claimed = transaction.execute(status -> {
                if (!lockOwner(id)) return false;
                return documents.claim(id, Instant.now()) == 1;
            });
            if (Boolean.TRUE.equals(claimed)) processClaimed(id);
        } catch (DataAccessException e) {
            // vẫn UPLOADED: được chạy lại ở lần khởi động sau
            log.error("Không nhận được tài liệu {} để xử lý: {}", id, e.getClass().getName());
        }
    }

    /**
     * Khóa dòng người dùng TRƯỚC dòng tài liệu, cùng thứ tự với sửa/xóa của người dùng. Đổi status làm InnoDB khóa
     * cả dòng users (khóa ngoại), nên khóa ngược thứ tự là deadlock. Trả false nếu tài liệu đã bị xóa.
     */
    private boolean lockOwner(long id) {
        return documents.findOwnerId(id).flatMap(users::findByIdForUpdate).isPresent();
    }

    void processClaimed(long id) {
        process(id, false);
    }

    /** @param ocr chạy ở luồng nhận dạng chữ, cho tài liệu đã biết là bản scan */
    private void process(long id, boolean ocr) {
        var document = documents.findById(id).orElse(null);
        if (document == null || document.getStatus() != DocumentStatus.PROCESSING) return;
        var path = document.getStoragePath();
        var kind = FileKind.of(path).orElse(FileKind.PDF);
        try {
            if (kind.isWord()) {
                convert(pathOf(path), kind, FileKind.viewPath(path));
                if (!documents.existsById(id)) { // bị xóa trong lúc đổi: đừng để lại bản PDF mồ côi
                    storage.delete(FileKind.viewPath(path));
                    return;
                }
            }
            // chữ trong file Word là chữ thật, nên ngắn vẫn nhận; PDF quá ít chữ là bản scan
            var pdf = ocr ? recognize(id, path)
                    : kind.isWord() ? extractor.extract(pathOf(FileKind.viewPath(path)), true)
                    : textLayer(path);
            if (pdf == null) {
                if (!ocr) queueScan(id, path);
                return;
            }
            var pieces = chunker.split(pdf.pages());
            // gọi Gemini ngoài giao dịch; tài liệu bị xóa giữa chừng thì dừng
            var texts = pieces.stream().map(TextChunk::content).toList();
            var vectors = AiUsage.in(document.getUser().getId(), id,
                    () -> embeddings.embed(texts, () -> documents.existsById(id)));
            if (vectors == null) return;
            finish(id, current -> {
                store.replace(current, pieces, vectors, embeddings.model());
                current.setStatus(DocumentStatus.READY);
                current.setPageCount(pdf.pageCount());
                current.setOcr(ocr);
            });
        } catch (AiUnavailableException e) {
            log.warn("Tài liệu {} chưa có embedding: {}", id, e.getMessage());
            fail(id, ProcessingError.AI_UNAVAILABLE);
        } catch (PdfProcessingException e) {
            fail(id, kind.isWord() && e.getFailure() == PdfFailure.NO_TEXT_LAYER ? ProcessingError.EMPTY_DOCUMENT
                    : ProcessingError.of(e.getFailure()));
        } catch (Throwable e) { // kể cả Error: tài liệu không được kẹt ở PROCESSING
            log.error("Xử lý tài liệu {} lỗi: {}", id, e.getClass().getName());
            fail(id, ProcessingError.INTERNAL);
        }
    }

    /** Trả null nếu là bản scan. */
    private ExtractedPdf textLayer(String path) {
        try {
            var pdf = extractor.extract(pathOf(path));
            return isScan(pdf) ? null : pdf;
        } catch (PdfProcessingException e) {
            if (e.getFailure() == PdfFailure.NO_TEXT_LAYER) return null;
            throw e;
        }
    }

    private void queueScan(long id, String path) {
        if (!converter.canOcr()) {
            fail(id, ProcessingError.NO_TEXT_LAYER);
        } else if (extractor.countPages(pathOf(path)) > MAX_OCR_PAGES) {
            fail(id, ProcessingError.OCR_TOO_MANY_PAGES);
        } else {
            execute(ocrExecutor, id, () -> process(id, true));
        }
    }

    /**
     * Nhận dạng chữ trong bản scan và cất bản có lớp chữ cạnh file gốc (FR-PRC-09). Trả null nếu đã ghi trạng thái lỗi
     * hoặc tài liệu bị xóa giữa chừng.
     */
    private ExtractedPdf recognize(long id, String path) {
        try {
            var plain = extractor.withoutForm(pathOf(path));
            try {
                convert(plain == null ? pathOf(path) : plain, FileKind.PDF, FileKind.ocrPath(path));
            } finally {
                if (plain != null) deleteQuietly(plain);
            }
            if (!documents.existsById(id)) {
                storage.delete(FileKind.ocrPath(path));
                return null;
            }
            return joined(extractor.extract(pathOf(FileKind.ocrPath(path))));
        } catch (PdfProcessingException e) {
            fail(id, switch (e.getFailure()) {
                case NO_TEXT_LAYER -> ProcessingError.EMPTY_DOCUMENT;
                case CONVERTER_UNAVAILABLE -> ProcessingError.OCR_UNAVAILABLE;
                case TOO_MUCH_TEXT -> ProcessingError.TOO_MUCH_TEXT;
                // PDFBox đã đọc được file này, nên đây là lỗi nhận dạng chứ không phải file hỏng
                default -> ProcessingError.OCR_FAILED;
            });
            return null;
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Không xóa được file tạm");
        }
    }

    /** Bộ nhận dạng chèn khoảng trắng giữa các chữ Nhật, Hán; để vậy thì tìm theo từ khóa không khớp. */
    static ExtractedPdf joined(ExtractedPdf pdf) {
        return new ExtractedPdf(pdf.pageCount(), pdf.pages().stream()
                .map(p -> new PageText(p.pageNumber(), CJK_GAP.matcher(p.text()).replaceAll(""))).toList());
    }

    /** Trung bình quá ít chữ mỗi trang: bản scan, chỉ có số trang hay dấu của máy quét (FR-PRC-05). */
    private static boolean isScan(ExtractedPdf pdf) {
        long visible = pdf.pages().stream()
                .mapToLong(p -> p.text().codePoints().filter(c -> !Character.isWhitespace(c)).count())
                .sum();
        return visible < (long) MIN_CHARS_PER_PAGE * pdf.pageCount();
    }

    /** Nhờ bộ chuyển đổi tạo bản PDF và cất cạnh file gốc (xử lý lại thì ghi đè). */
    private void convert(Path source, FileKind kind, String target) {
        var pdf = converter.toPdf(source, kind);
        try {
            try (var in = Files.newInputStream(pdf)) {
                storage.write(target, in);
            } finally {
                Files.deleteIfExists(pdf);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path pathOf(String storedPath) {
        try {
            return storage.load(storedPath).getFile().toPath();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void fail(long id, ProcessingError error) {
        try {
            finish(id, current -> {
                chunks.deleteByDocumentId(id);
                markFailed(current, error);
            });
        } catch (RuntimeException e) {
            // ghi trạng thái cũng lỗi (mất DB...): lần quét tài liệu kẹt sẽ xử lý
            log.error("Không ghi được trạng thái lỗi của tài liệu {}: {}", id, e.getClass().getName());
        }
    }

    private static void markFailed(Document document, ProcessingError error) {
        document.setStatus(DocumentStatus.FAILED);
        document.setErrorCode(error.name());
        document.setErrorMessage(error.message());
    }

    /** Khóa dòng tài liệu; chỉ ghi khi nó còn tồn tại và vẫn đang PROCESSING. */
    private void finish(long id, Consumer<Document> change) {
        transaction.executeWithoutResult(status -> {
            if (!lockOwner(id)) return;
            documents.lockById(id)
                    .filter(d -> d.getStatus() == DocumentStatus.PROCESSING)
                    .ifPresent(d -> {
                        change.accept(d);
                        d.setProcessedAt(Instant.now());
                    });
        });
    }

    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        failStale();
        List<Long> waiting = documents.findIdsByStatus(DocumentStatus.UPLOADED);
        waiting.forEach(this::submitNew);
    }

    /** PROCESSING quá 15 phút mà không còn tác vụ nào chạy (server khởi động lại) → FAILED/INTERRUPTED. */
    @Scheduled(initialDelay = 5 * 60_000, fixedDelay = 5 * 60_000)
    void failStale() {
        var before = Instant.now().minus(STALE_MINUTES, ChronoUnit.MINUTES);
        documents.findStaleProcessing(before).stream()
                .filter(id -> !active.containsKey(id))
                .forEach(id -> fail(id, ProcessingError.INTERRUPTED));
    }
}
