-- FR-WIKI-01..03: trang wiki Markdown do Gemini viết, mỗi tài liệu một trang; document_id NULL là trang mục lục.
-- body chỉ là phần thân mô hình viết; tiêu đề và liên kết được ghép khi đọc/xuất.
-- source_processed_at = documents.processed_at lúc sinh: khác nhau là tài liệu đã được xử lý lại (FR-WIKI-02).
CREATE TABLE wiki_pages (
    id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id             BIGINT       NOT NULL,
    document_id         BIGINT       NULL,
    slug                VARCHAR(100) NOT NULL,
    title               VARCHAR(255) NOT NULL,
    body                MEDIUMTEXT   NULL,
    status              VARCHAR(10)  NOT NULL,
    error_code          VARCHAR(40)  NULL,
    language            VARCHAR(2)   NULL,
    model               VARCHAR(60)  NULL,
    prompt_version      VARCHAR(60)  NULL,
    source_processed_at DATETIME(6)  NULL,
    generated_at        DATETIME(6)  NULL,
    created_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_wiki_pages_slug (user_id, slug),
    UNIQUE KEY uk_wiki_pages_document (document_id),
    CONSTRAINT fk_wiki_pages_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_wiki_pages_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;
