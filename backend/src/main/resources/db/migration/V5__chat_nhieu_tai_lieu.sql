-- FR-CHAT-11: phiên hỏi trên một tài liệu (DOCUMENT), nhiều tài liệu (MULTI) hoặc một danh mục (CATEGORY).
-- Xóa danh mục thì phiên còn lại để đọc lịch sử.
ALTER TABLE chat_sessions
    MODIFY document_id BIGINT NULL,
    ADD COLUMN scope       VARCHAR(10) NOT NULL DEFAULT 'DOCUMENT',
    ADD COLUMN category_id BIGINT      NULL,
    ADD CONSTRAINT fk_chat_sessions_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE SET NULL;

CREATE TABLE chat_session_documents (
    session_id  BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    PRIMARY KEY (session_id, document_id),
    CONSTRAINT fk_session_documents_session FOREIGN KEY (session_id) REFERENCES chat_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_session_documents_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;
