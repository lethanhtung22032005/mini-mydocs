-- FR-STU: thẻ ôn tập lặp lại ngắt quãng. due_on và study_date là ngày theo giờ Việt Nam (BR-10).
-- user_id lặp lại từ documents để đếm thẻ đến hạn của một người mà không phải nối bảng.
CREATE TABLE flashcards (
    id            BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT        NOT NULL,
    document_id   BIGINT        NOT NULL,
    question      VARCHAR(500)  NOT NULL,
    answer        VARCHAR(2000) NOT NULL,
    page_number   INT           NULL,
    ease          INT           NOT NULL DEFAULT 250,
    interval_days INT           NOT NULL DEFAULT 0,
    reviews       INT           NOT NULL DEFAULT 0,
    due_on        DATE          NOT NULL,
    created_at    DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY idx_flashcards_due (user_id, due_on),
    KEY idx_flashcards_document (document_id),
    CONSTRAINT fk_flashcards_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_flashcards_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;

-- Số lần ôn mỗi ngày, để tính chuỗi ngày học; còn nguyên khi xóa thẻ hay tài liệu.
CREATE TABLE study_days (
    user_id    BIGINT NOT NULL,
    study_date DATE   NOT NULL,
    reviews    INT    NOT NULL,
    PRIMARY KEY (user_id, study_date),
    CONSTRAINT fk_study_days_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_ci;
