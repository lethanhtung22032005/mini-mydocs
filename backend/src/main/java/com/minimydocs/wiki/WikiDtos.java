package com.minimydocs.wiki;

import java.time.Instant;
import java.util.List;

public final class WikiDtos {
    private WikiDtos() {}

    /**
     * Trạng thái wiki của người dùng (FR-WIKI-04). {@code total/done/failed/stopped} là của lần cập nhật đang chạy,
     * hoặc lần gần nhất kể từ khi máy chủ khởi động; {@code updatedAt} là lúc mục lục được dựng lần cuối.
     *
     * @param pendingDocuments số tài liệu sẵn sàng chưa có trang, có trang lỗi hoặc đã xử lý lại sau lần sinh trước
     */
    public record Status(boolean running, int total, int done, int failed, boolean stopped, Instant startedAt,
            Instant finishedAt, Instant updatedAt, int pendingDocuments, List<PageInfo> pages) {}

    /** {@code documentId} null là trang mục lục; {@code hasContent} false là trang chưa sinh được lần nào. */
    public record PageInfo(String slug, String title, Long documentId, WikiStatus status, Instant generatedAt,
            boolean hasContent) {}

    /** Nội dung Markdown đã ghép tiêu đề và liên kết trong ứng dụng. */
    public record Page(String slug, String title, Long documentId, WikiStatus status, Instant generatedAt,
            String content) {}
}
