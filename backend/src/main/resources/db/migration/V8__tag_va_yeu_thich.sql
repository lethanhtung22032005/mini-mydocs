-- FR-DOC-07: tag (nhiều tag mỗi tài liệu) và cờ yêu thích. Tag không còn tài liệu nào dùng thì ứng dụng xóa.
CREATE TABLE tags (
    id      BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT      NOT NULL,
    name    VARCHAR(30) NOT NULL,
    UNIQUE KEY uk_tags_user_name (user_id, name),
    CONSTRAINT fk_tags_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

CREATE TABLE document_tags (
    document_id BIGINT NOT NULL,
    tag_id      BIGINT NOT NULL,
    PRIMARY KEY (document_id, tag_id),
    KEY idx_document_tags_tag (tag_id),
    CONSTRAINT fk_document_tags_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_tags_tag FOREIGN KEY (tag_id) REFERENCES tags (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

ALTER TABLE documents
    ADD COLUMN favorite BOOLEAN NOT NULL DEFAULT FALSE;
