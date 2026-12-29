package com.minimydocs.wiki;

import com.minimydocs.ai.AiLanguage;
import com.minimydocs.ai.AiOperation;
import com.minimydocs.ai.AiQuota;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.WikiGenerator;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.GlobalExceptionHandler;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentDeletedEvent;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.document.StorageService;
import com.minimydocs.processing.PageText;
import com.minimydocs.processing.PageTexts;
import com.minimydocs.wiki.WikiMarkdown.Entry;
import com.minimydocs.wiki.WikiMarkdown.Links;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cập nhật wiki chạy nền, mỗi người dùng một lần cùng lúc (FR-WIKI-01, 02). Gemini được gọi ngoài giao dịch; lỗi AI
 * chỉ đánh dấu trang, không xóa phần thân cũ (FR-WIKI-05). Hai lần lỗi AI liên tiếp thì dừng sớm (thường là hết hạn
 * mức của Gemini) và hết lượt wiki trong ngày của người dùng cũng vậy; các tài liệu còn lại chờ lần sau. Tiến độ giữ trong bộ nhớ của một tiến trình.
 */
@Slf4j
@Service
public class WikiService {
    private static final int STOP_AFTER_FAILURES = 2;
    private static final String QUOTA = "AI_QUOTA_EXCEEDED";
    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{1,100}");

    /** Tiến độ của lần cập nhật; các trường đổi trong luồng nền, đọc ở luồng HTTP. */
    private static final class Progress {
        final Instant startedAt = Instant.now();
        volatile int total;
        volatile int done;
        volatile int failed;
        volatile boolean stopped;
        volatile Instant finishedAt;
    }

    private final Map<Long, Progress> running = new ConcurrentHashMap<>();
    private final Map<Long, Progress> finished = new ConcurrentHashMap<>();

    private final WikiPageRepository pages;
    private final DocumentRepository documents;
    private final DocumentChunkRepository chunks;
    private final UserRepository users;
    private final OwnershipService ownership;
    private final StorageService storage;
    private final WikiGenerator generator;
    private final AiQuota quota;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;

    WikiService(WikiPageRepository pages, DocumentRepository documents, DocumentChunkRepository chunks,
            UserRepository users, OwnershipService ownership, StorageService storage, WikiGenerator generator,
            AiQuota quota, @Qualifier("wikiExecutor") TaskExecutor executor, PlatformTransactionManager transactionManager) {
        this.pages = pages;
        this.documents = documents;
        this.chunks = chunks;
        this.users = users;
        this.ownership = ownership;
        this.storage = storage;
        this.generator = generator;
        this.quota = quota;
        this.executor = executor;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public WikiDtos.Status build(long userId) {
        if (documents.findByUserIdAndStatusOrderById(userId, DocumentStatus.READY).isEmpty()) {
            throw new ApiException(ErrorCode.WIKI_NO_DOCUMENTS);
        }
        if (!generator.available()) {
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        // không còn gì để sinh thì không tốn lượt nào, vẫn cho cập nhật mục lục
        if (!running.containsKey(userId) && !pending(userId, pages.findByUserIdOrderById(userId)).isEmpty()) {
            quota.requireAvailable(userId, AiOperation.WIKI);
        }
        var progress = new Progress();
        if (running.putIfAbsent(userId, progress) != null) {
            throw new ApiException(ErrorCode.WIKI_BUILD_RUNNING);
        }
        try {
            executor.execute(() -> run(userId, progress));
        } catch (RejectedExecutionException e) {
            running.remove(userId, progress);
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        return status(userId);
    }

    public WikiDtos.Status status(long userId) {
        var progress = running.get(userId);
        boolean active = progress != null;
        if (progress == null) progress = finished.get(userId);
        var all = pages.findByUserIdOrderById(userId);
        var index = all.stream().filter(p -> p.getDocument() == null).findFirst();
        var infos = new ArrayList<WikiDtos.PageInfo>();
        var language = language(userId);
        index.ifPresent(p -> infos.add(info(p, language)));
        all.stream().filter(p -> p.getDocument() != null)
                .sorted((x, y) -> x.getDocument().getTitle().compareToIgnoreCase(y.getDocument().getTitle()))
                .forEach(p -> infos.add(info(p, language)));
        return new WikiDtos.Status(active, progress == null ? 0 : progress.total, progress == null ? 0 : progress.done,
                progress == null ? 0 : progress.failed, progress != null && progress.stopped,
                progress == null ? null : progress.startedAt, progress == null ? null : progress.finishedAt,
                index.map(WikiPage::getGeneratedAt).orElse(null), pending(userId, all).size(), infos);
    }

    public WikiDtos.Page page(long userId, String slug) {
        if (slug == null || !SLUG.matcher(slug).matches()) throw new ApiException(ErrorCode.NOT_FOUND);
        if (WikiMarkdown.INDEX_SLUG.equals(slug)) {
            var index = pages.findByUserIdAndDocumentIsNull(userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
            var language = language(userId);
            // dựng lại từ các trang hiện có: tài liệu bị xóa thì biến khỏi mục lục ngay
            var content = WikiMarkdown.index(entries(pages.findByUserIdOrderById(userId)), Links.APP, language);
            return new WikiDtos.Page(slug, WikiMarkdown.indexTitle(language), null, index.getStatus(), index.getGeneratedAt(), content);
        }
        var page = pages.findByUserIdAndSlug(userId, slug)
                .filter(p -> p.getDocument() != null)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        var document = page.getDocument();
        return new WikiDtos.Page(slug, document.getTitle(), document.getId(), page.getStatus(), page.getGeneratedAt(),
                compose(page, Links.APP, language(userId)));
    }

    /** Toàn bộ wiki dạng zip, liên kết giữa các file .md (FR-WIKI-03). */
    public byte[] export(long userId) {
        var files = files(userId);
        if (files.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND);
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private void run(long userId, Progress progress) {
        try {
            var language = users.findById(userId).map(u -> u.getAiLanguage()).orElse(null);
            if (language == null) return; // tài khoản vừa bị xóa
            var todo = pending(userId, pages.findByUserIdOrderById(userId));
            progress.total = todo.size();
            int failures = 0;
            for (var document : todo) {
                if (failures >= STOP_AFTER_FAILURES) {
                    progress.stopped = true;
                    break;
                }
                var result = generate(userId, document, language);
                if (QUOTA.equals(result)) {
                    progress.stopped = true;
                    break;
                }
                if (result != null) {
                    progress.failed++;
                    if ("AI_UNAVAILABLE".equals(result)) failures++;
                } else {
                    failures = 0;
                }
                progress.done++;
            }
            saveIndex(userId);
            writeFiles(userId);
        } catch (RuntimeException e) {
            log.error("Cập nhật wiki của người dùng {} lỗi: {}", userId, GlobalExceptionHandler.describe(e));
        } finally {
            progress.finishedAt = Instant.now();
            finished.put(userId, progress);
            running.remove(userId, progress);
        }
    }

    /** @return null nếu thành công, {@link #QUOTA} nếu hết lượt (trang giữ nguyên), không thì mã lỗi đã ghi vào trang */
    private String generate(long userId, Document document, String language) {
        long documentId = document.getId();
        var processedAt = document.getProcessedAt();
        var sections = PageTexts.merge(chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(documentId, userId)
                .stream().map(c -> new PageText(c.getPageNumber(), c.getContent())).toList())
                .stream().map(p -> new WikiGenerator.Section(p.pageNumber(), p.text())).toList();
        if (sections.isEmpty()) {
            save(userId, documentId, page -> fail(page, "NO_TEXT"));
            return "NO_TEXT";
        }
        AiQuota.Ticket ticket;
        try {
            ticket = quota.reserve(userId, AiOperation.WIKI);
        } catch (ApiException e) {
            if (e.getCode() != ErrorCode.AI_QUOTA_EXCEEDED) throw e;
            return QUOTA;
        }
        String body;
        String error;
        try {
            body = AiUsage.in(userId, documentId, () -> generator.write(sections, language));
            error = null;
        } catch (AiUnavailableException e) {
            quota.refund(ticket);
            body = null;
            error = "AI_UNAVAILABLE";
        } catch (RuntimeException e) {
            log.warn("Viết trang wiki cho tài liệu {} lỗi: {}", documentId, e.getClass().getName());
            body = null;
            error = "INTERNAL";
        }
        var written = body;
        var code = error;
        save(userId, documentId, page -> {
            if (code != null) {
                fail(page, code);
                return;
            }
            page.setBody(written);
            page.setStatus(WikiStatus.READY);
            page.setErrorCode(null);
            page.setLanguage(language);
            page.setModel(generator.model());
            page.setPromptVersion(WikiGenerator.PROMPT_VERSION);
            // giá trị lúc đọc chữ: tài liệu được xử lý lại trong lúc chờ Gemini thì lần sau sinh lại
            page.setSourceProcessedAt(processedAt);
            page.setGeneratedAt(Instant.now());
        });
        return code;
    }

    private static void fail(WikiPage page, String code) {
        page.setStatus(WikiStatus.FAILED);
        page.setErrorCode(code);
    }

    /** Khóa dòng người dùng trước (cùng thứ tự với sửa/xóa tài liệu); tài liệu đã bị xóa thì bỏ qua. */
    private void save(long userId, long documentId, java.util.function.Consumer<WikiPage> change) {
        transaction.executeWithoutResult(status -> {
            var user = users.findByIdForUpdate(userId).orElse(null);
            if (user == null) return;
            Document document;
            try {
                document = ownership.document(documentId, userId);
            } catch (ApiException e) {
                return;
            }
            var page = pages.findByUserIdAndDocumentId(userId, documentId).orElseGet(() -> {
                var created = new WikiPage();
                created.setUser(user);
                created.setDocument(document);
                created.setSlug(WikiMarkdown.slug(document.getTitle(), documentId));
                return created;
            });
            page.setTitle(document.getTitle());
            change.accept(page);
            pages.saveAndFlush(page);
        });
    }

    private void saveIndex(long userId) {
        transaction.executeWithoutResult(status -> {
            var user = users.findByIdForUpdate(userId).orElse(null);
            if (user == null) return;
            var language = AiLanguage.of(user.getAiLanguage());
            var index = pages.findByUserIdAndDocumentIsNull(userId).orElseGet(() -> {
                var created = new WikiPage();
                created.setUser(user);
                created.setSlug(WikiMarkdown.INDEX_SLUG);
                created.setTitle(WikiMarkdown.indexTitle(language));
                return created;
            });
            index.setBody(WikiMarkdown.index(entries(pages.findByUserIdOrderById(userId)), Links.FILE, language));
            index.setStatus(WikiStatus.READY);
            index.setGeneratedAt(Instant.now());
            pages.saveAndFlush(index);
        });
    }

    /** Tài liệu bị xóa: xóa ngay file .md của nó và ghi lại mục lục (FR-WIKI-02). */
    @EventListener
    void onDocumentDeleted(DocumentDeletedEvent event) {
        try {
            if (!storage.list(event.userId() + "/wiki").isEmpty()) writeFiles(event.userId());
        } catch (RuntimeException e) {
            log.warn("Không dọn được thư mục wiki sau khi xóa tài liệu {}: {}", event.documentId(),
                    e.getClass().getName());
        }
    }

    /**
     * Ghi thư mục storage/{userId}/wiki và xóa file của trang không còn (FR-WIKI-02, 03). Chạy dưới khóa dòng người
     * dùng như thao tác xóa tài liệu, nên không ghi lại file của tài liệu vừa bị xóa.
     */
    private void writeFiles(long userId) {
        transaction.executeWithoutResult(status -> {
            if (users.findByIdForUpdate(userId).isEmpty()) return;
            var dir = userId + "/wiki";
            var files = files(userId);
            for (var file : files.entrySet()) {
                storage.write(dir + "/" + file.getKey(),
                        new ByteArrayInputStream(file.getValue().getBytes(StandardCharsets.UTF_8)));
            }
            var keep = new HashSet<>(files.keySet());
            for (var name : storage.list(dir)) {
                if (name.endsWith(".md") && !keep.contains(name)) storage.delete(dir + "/" + name);
            }
        });
    }

    /** Tên file → nội dung; rỗng nếu chưa có trang nào. */
    private Map<String, String> files(long userId) {
        var all = pages.findByUserIdOrderById(userId);
        var result = new LinkedHashMap<String, String>();
        if (all.isEmpty()) return result;
        var language = language(userId);
        result.put(WikiMarkdown.INDEX_SLUG + ".md", WikiMarkdown.index(entries(all), Links.FILE, language));
        all.stream().filter(p -> p.getDocument() != null)
                .forEach(p -> result.put(p.getSlug() + ".md", compose(p, Links.FILE, language)));
        return result;
    }

    private AiLanguage language(long userId) {
        return AiLanguage.of(users.findById(userId).map(u -> u.getAiLanguage()).orElse(null));
    }

    private static List<Entry> entries(List<WikiPage> all) {
        return all.stream().filter(p -> p.getDocument() != null)
                .map(p -> new Entry(p.getDocument().getTitle(), p.getSlug(), p.getBody()))
                .toList();
    }

    /** Khung trang theo ngôn ngữ của phần thân; trang chưa có thân thì theo Settings. */
    private static String compose(WikiPage page, Links links, AiLanguage current) {
        var document = page.getDocument();
        var language = page.getBody() == null ? current : AiLanguage.of(page.getLanguage());
        return WikiMarkdown.page(document.getTitle(), document.getId(), document.getPageCount(), page.getBody(), links,
                language);
    }

    private static WikiDtos.PageInfo info(WikiPage p, AiLanguage language) {
        var document = p.getDocument();
        return new WikiDtos.PageInfo(p.getSlug(), document == null ? WikiMarkdown.indexTitle(language) : document.getTitle(),
                document == null ? null : document.getId(), p.getStatus(), p.getGeneratedAt(), p.getBody() != null);
    }

    /** Tài liệu sẵn sàng cần sinh (lại): chưa có trang, trang lỗi, đã xử lý lại, đổi ngôn ngữ hoặc đổi prompt. */
    private List<Document> pending(long userId, List<WikiPage> all) {
        var language = language(userId).code();
        var byDocument = all.stream().filter(p -> p.getDocument() != null)
                .collect(Collectors.toMap(p -> p.getDocument().getId(), Function.identity()));
        return documents.findByUserIdAndStatusOrderById(userId, DocumentStatus.READY).stream()
                .filter(d -> {
                    var page = byDocument.get(d.getId());
                    return page == null || page.getStatus() == WikiStatus.FAILED
                            || !Objects.equals(page.getSourceProcessedAt(), d.getProcessedAt())
                            || !Objects.equals(page.getLanguage(), language)
                            || !WikiGenerator.PROMPT_VERSION.equals(page.getPromptVersion());
                })
                .toList();
    }
}
