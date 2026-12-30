-- FR-PRC-09: PDF scan đã được nhận dạng chữ. Bản có lớp chữ nằm cạnh file gốc, tên thêm ".ocr.pdf".
ALTER TABLE documents
    ADD COLUMN ocr BOOLEAN NOT NULL DEFAULT FALSE;
