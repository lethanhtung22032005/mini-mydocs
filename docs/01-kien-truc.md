# Kiến trúc tổng thể (T007)

Nguồn yêu cầu: `../../SRS_Mini_MyDocs.docx`. Khi hai bên khác nhau, SRS đúng.

## Thành phần

```mermaid
flowchart LR
    U[Trình duyệt] -->|HTTP/HTTPS| N[Nginx<br/>React SPA + proxy /api]
    N --> B[Spring Boot 3<br/>REST API]
    B --> DB[(MySQL 8<br/>dữ liệu + vector)]
    B --> FS[(Volume file<br/>userId/uuid.pdf, .docx, .doc)]
    B --> LO[LibreOffice, OCRmyPDF<br/>Word, bản scan → PDF có chữ]
    B -->|Spring AI| G[Gemini API<br/>chat + embedding]
```

| Thành phần | Công nghệ |
|---|---|
| Frontend | React, Vite, Tailwind CSS, react-pdf |
| Backend | Java 21, Spring Boot 3.5.16, Spring AI 1.1.8 |
| CSDL | MySQL 8 (utf8mb4), Flyway |
| AI | `gemini-3.8-flash` (chat), `gemini-embedding-001` 768 chiều |
| Đổi Word sang PDF | LibreOffice (tiến trình riêng cho mỗi file; với Docker thì ở container riêng không có mạng, nối qua Unix socket) |
| Chạy | Docker Compose; bản production thêm HTTPS, sao lưu ([hướng dẫn](08-trien-khai.md)) |

## Luồng xử lý tài liệu

```mermaid
stateDiagram-v2
    [*] --> UPLOADED: upload hợp lệ
    UPLOADED --> PROCESSING: chạy nền sau khi commit
    PROCESSING --> READY: 100% chunk có embedding
    PROCESSING --> FAILED: error_code
    FAILED --> PROCESSING: Xử lý lại
    READY --> PROCESSING: Xử lý lại
```

Các bước: file Word thì đổi sang PDF → kiểm tra mã hóa và số trang → đọc text từng trang → kiểm tra lớp chữ (≥ 50 ký tự/trang) → làm sạch → chia chunk trong từng trang → embedding theo lô ≤ 100 → `READY`.

- Thread pool riêng, 2 luồng. Khởi động sau khi transaction upload commit.
- Mã lỗi: `NO_TEXT_LAYER`, `ENCRYPTED`, `CORRUPTED`, `TOO_MANY_PAGES`, `AI_UNAVAILABLE`, `INTERRUPTED`, `INTERNAL`.
- Xử lý lại: tối đa 3 lần/tài liệu/giờ. Xóa chunk cũ trước khi chạy.
- Khi khởi động, tài liệu kẹt `PROCESSING` quá 15 phút chuyển thành `FAILED/INTERRUPTED`.
- Trước mỗi lần ghi, kiểm tra tài liệu còn tồn tại (người dùng có thể đã xóa).

## Luồng hỏi đáp (RAG)

1. Embedding câu hỏi (cùng model với tài liệu).
2. Lọc chunk theo `userId` và phạm vi của phiên (một tài liệu, nhiều tài liệu, danh mục, cả thư viện), rồi tính cosine
   trong Java trên vector giữ ở bộ nhớ.
3. Bỏ chunk dưới ngưỡng, xếp lại theo từ khóa (FULLTEXT), lấy top 5; phạm vi nhiều tài liệu thì mỗi tài liệu tối đa 3. Không có chunk nào → trả "không tìm thấy", **không gọi Gemini**.
4. Gửi quy tắc, ngữ cảnh đánh số, 6 tin nhắn gần nhất và câu hỏi.
5. Nhận JSON `answer`, `usedSources`, `notFound`; bản trả dạng dòng (SSE) nhận văn bản thường và đọc nguồn từ ký hiệu `[n]`.
6. Bỏ số nguồn không có thật. Trang và đoạn trích lấy từ CSDL, không lấy từ câu trả lời.

## Tóm tắt

- ≤ 30 trang: 1 lần gọi. > 30 trang: tóm tắt từng nhóm 15 trang rồi gộp.
- Text theo trang được ghép lại từ chunk đã làm sạch, bỏ phần chồng lấn (`PageTexts.merge`), không đọc lại file PDF.
- Mỗi (tài liệu, kiểu, khoảng trang) lưu một bản. Mở lại thì đọc bản đã lưu, không gọi Gemini.

## Wiki

Mỗi tài liệu `READY` có một trang Markdown do Gemini viết, chạy nền khi người dùng yêu cầu. Chỉ phần thân được lưu; tiêu đề,
mục lục và liên kết ghép lại lúc đọc hoặc xuất `.zip`. Tài liệu không đổi thì không sinh lại.

## Ràng buộc kiến trúc

- Truy xuất nằm sau interface `RetrievalService` để sau này đổi được sang pgvector/Qdrant.
- Thiếu API key hoặc Gemini lỗi, ứng dụng vẫn khởi động và vẫn quản lý, xem được tài liệu (NFR-REL-01).
- Lý do của các lựa chọn chính và giới hạn: [Quyết định kỹ thuật](09-quyet-dinh-ky-thuat.md).
