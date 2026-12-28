-- FR-RET-08: chỉ mục chữ cho tìm kiếm kết hợp. ngram để tìm được cả tiếng Nhật, Trung (không có dấu cách).
-- Phải tắt stopword lúc tạo: với ngram, mọi cặp ký tự chứa "a" hay "i" đều bị coi là stopword và mất khỏi chỉ mục.
-- Tùy chọn này được lưu cùng chỉ mục nên áp dụng cho cả dữ liệu thêm sau.
SET SESSION innodb_ft_enable_stopword = OFF;
ALTER TABLE document_chunks ADD FULLTEXT KEY ft_chunks_content (content) WITH PARSER ngram;
SET SESSION innodb_ft_enable_stopword = DEFAULT;
