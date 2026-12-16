-- FR-CHAT-10: mỗi tài liệu có nhiều phiên, mỗi phiên có tên. Index mới thay cho UNIQUE (khóa ngoại cần một index).
ALTER TABLE chat_sessions
    ADD COLUMN title VARCHAR(100) NULL,
    ADD KEY idx_chat_sessions_document (document_id, user_id, updated_at),
    DROP INDEX uk_chat_sessions_document;
