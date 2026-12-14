-- Schema MVP, theo docs/02-co-so-du-lieu.md. Thời gian lưu UTC.
-- Collation as_ci: không phân biệt hoa thường, có phân biệt dấu.

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    avatar_path   VARCHAR(255),
    ai_language   VARCHAR(2)   NOT NULL DEFAULT 'vi',
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_users_email (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE login_attempts (
    email        VARCHAR(255) NOT NULL PRIMARY KEY,
    failed_count INT          NOT NULL DEFAULT 0,
    locked_until DATETIME(6)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE refresh_tokens (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    token_hash CHAR(64)    NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6),
    UNIQUE KEY uk_refresh_tokens_hash (token_hash),
    KEY idx_refresh_tokens_user (user_id),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE categories (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    name       VARCHAR(50) NOT NULL,
    color      CHAR(7)     NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_categories_user_name (user_id, name),
    CONSTRAINT fk_categories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE documents (
    id                     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id                BIGINT       NOT NULL,
    category_id            BIGINT,
    title                  VARCHAR(255) NOT NULL,
    original_name          VARCHAR(255) NOT NULL,
    storage_path           VARCHAR(255) NOT NULL,
    size_bytes             BIGINT       NOT NULL,
    checksum_sha256        CHAR(64)     NOT NULL,
    page_count             INT,
    status                 VARCHAR(20)  NOT NULL DEFAULT 'UPLOADED',
    error_code             VARCHAR(40),
    error_message          VARCHAR(500),
    processing_started_at  DATETIME(6),
    processed_at           DATETIME(6),
    reprocess_count        INT          NOT NULL DEFAULT 0,
    reprocess_window_start DATETIME(6),
    created_at             DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at             DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY idx_documents_user_status (user_id, status, created_at),
    KEY idx_documents_user_checksum (user_id, checksum_sha256),
    KEY idx_documents_category (category_id),
    CONSTRAINT fk_documents_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_documents_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE document_chunks (
    id              BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    document_id     BIGINT NOT NULL,
    page_number     INT    NOT NULL,
    chunk_index     INT    NOT NULL,
    content         TEXT   NOT NULL,
    token_count     INT    NOT NULL,
    embedding       BLOB,
    embedding_model VARCHAR(60),
    UNIQUE KEY uk_chunks_document_index (document_id, chunk_index),
    CONSTRAINT fk_chunks_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE summaries (
    id             BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    document_id    BIGINT      NOT NULL,
    language       VARCHAR(2)  NOT NULL,
    overview       TEXT        NOT NULL,
    key_points     JSON        NOT NULL,
    keywords       JSON        NOT NULL,
    model          VARCHAR(60) NOT NULL,
    prompt_version VARCHAR(60) NOT NULL,
    created_at     DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_summaries_document (document_id),
    CONSTRAINT fk_summaries_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE chat_sessions (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    document_id BIGINT      NOT NULL,
    created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_chat_sessions_document (document_id),
    KEY idx_chat_sessions_user (user_id),
    CONSTRAINT fk_chat_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_sessions_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE chat_messages (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_id BIGINT      NOT NULL,
    role       VARCHAR(10) NOT NULL,
    content    TEXT        NOT NULL,
    not_found  BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY idx_chat_messages_session (session_id, created_at),
    CONSTRAINT fk_chat_messages_session FOREIGN KEY (session_id) REFERENCES chat_sessions (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- Không trỏ tới document_chunks: xử lý lại xóa chunk nhưng trích dẫn cũ vẫn phải hiển thị
CREATE TABLE message_citations (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    message_id  BIGINT       NOT NULL,
    source_no   INT          NOT NULL,
    document_id BIGINT       NOT NULL,
    page_number INT          NOT NULL,
    excerpt     VARCHAR(300) NOT NULL,
    score       DOUBLE       NOT NULL,
    KEY idx_citations_message (message_id),
    KEY idx_citations_document (document_id),
    CONSTRAINT fk_citations_message FOREIGN KEY (message_id) REFERENCES chat_messages (id) ON DELETE CASCADE,
    CONSTRAINT fk_citations_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE ai_usage_logs (
    id            BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT      NOT NULL,
    document_id   BIGINT,
    operation     VARCHAR(20) NOT NULL,
    model         VARCHAR(60) NOT NULL,
    input_tokens  INT,
    output_tokens INT,
    latency_ms    INT,
    status        VARCHAR(10) NOT NULL,
    error_code    VARCHAR(40),
    created_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY idx_ai_usage_user (user_id, created_at),
    KEY idx_ai_usage_document (document_id),
    CONSTRAINT fk_ai_usage_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_usage_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;
