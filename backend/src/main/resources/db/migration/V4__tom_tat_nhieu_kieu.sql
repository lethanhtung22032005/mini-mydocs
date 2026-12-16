-- FR-SUM-08: lưu nhiều bản theo kiểu và khoảng trang. page_from = page_to = 0 là cả tài liệu.
-- Index UNIQUE mới bắt đầu bằng document_id nên vẫn phục vụ khóa ngoại.
ALTER TABLE summaries
    ADD COLUMN style     VARCHAR(12) NOT NULL DEFAULT 'KEY_POINTS',
    ADD COLUMN page_from INT         NOT NULL DEFAULT 0,
    ADD COLUMN page_to   INT         NOT NULL DEFAULT 0,
    ADD UNIQUE KEY uk_summaries_variant (document_id, style, page_from, page_to),
    DROP INDEX uk_summaries_document;
