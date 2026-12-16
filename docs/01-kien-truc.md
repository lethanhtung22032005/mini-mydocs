# Kiến trúc tổng thể (T007)

Nguồn yêu cầu: `../../SRS_Mini_MyDocs.docx`. Khi hai bên khác nhau, SRS đúng.

## Thành phần

```mermaid
flowchart LR
    U[Trình duyệt] -->|HTTP/HTTPS| N[Nginx<br/>React SPA + proxy /api]
    N --> B[Spring Boot 3<br/>REST API]
    B --> DB[(MySQL 8<br/>dữ liệu + vector)]
    B --> FS[(Volume file<br/>userId/uuid.pdf, .docx, .doc)]
    B --> LO[LibreOffice<br/>Word → PDF]
    B -->|Spring AI| G[Gemini API<br/>chat + embedding]
```

| Thành phần | Công nghệ |
|---|---|
| Frontend | React, Vite, Tailwind CSS, react-pdf |
| Backend | Java 21, Spring Boot 3.5.16, Spring AI 1.1.8 |
| CSDL | MySQL 8 (utf8mb4), Flyway |
| AI | `gemini-3.8-flash` (chat), `gemini-embedding-001` 768 chiều |
| Chạy | Docker Compose |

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

Các bước: kiểm tra mã hóa và số trang → đọc text từng trang → kiểm tra lớp chữ (≥ 50 ký tự/trang) → làm sạch → chia chunk trong từng trang → embedding theo lô ≤ 100 → `READY`.

- Thread pool riêng, 2 luồng. Khởi động sau khi transaction upload commit.
- Mã lỗi: `NO_TEXT_LAYER`, `ENCRYPTED`, `CORRUPTED`, `TOO_MANY_PAGES`, `AI_UNAVAILABLE`, `INTERRUPTED`, `INTERNAL`.
- Xử lý lại: tối đa 3 lần/tài liệu/giờ. Xóa chunk cũ trước khi chạy.
- Khi khởi động, tài liệu kẹt `PROCESSING` quá 15 phút chuyển thành `FAILED/INTERRUPTED`.
- Trước mỗi lần ghi, kiểm tra tài liệu còn tồn tại (người dùng có thể đã xóa).

## Luồng hỏi đáp (RAG)

1. Embedding câu hỏi (cùng model với tài liệu).
2. Lọc chunk theo `userId` và `documentId`, rồi tính cosine trong Java.
3. Lấy top 5 chunk đạt ngưỡng. Không có chunk nào → trả "không tìm thấy", **không gọi Gemini**.
4. Gửi quy tắc, ngữ cảnh đánh số, 6 tin nhắn gần nhất và câu hỏi.
5. Nhận JSON `answer`, `usedSources`, `notFound`.
6. Bỏ số nguồn không có thật. Trang và đoạn trích lấy từ CSDL, không lấy từ câu trả lời.

## Tóm tắt

- ≤ 30 trang: 1 lần gọi. > 30 trang: tóm tắt từng nhóm 15 trang rồi gộp.
- Text theo trang được ghép lại từ chunk đã làm sạch, bỏ phần chồng lấn (`PageTexts.merge`), không đọc lại file PDF.
- Đã có bản tóm tắt thì trả bản lưu, không gọi Gemini.

## Ràng buộc kiến trúc

- Truy xuất vector nằm sau interface `RetrievalService` để sau này đổi được sang pgvector/Qdrant.
- **Thiếu API key hoặc Gemini lỗi, ứng dụng vẫn phải khởi động và quản lý/xem tài liệu được** (NFR-REL-01). Cấu hình không được bắt buộc biến `GEMINI_API_KEY` như code thử đang làm; phải kiểm chứng ở T033.
- Giai đoạn Advanced thêm: SSE cho chat streaming, CI/CD, HTTPS trên VPS.

## Cần đo lại khi làm thật

- Ngưỡng 0,55 của SRS có thể quá thấp: code thử cho câu không liên quan đạt 0,574. Đo ở T036 bằng bộ câu hỏi mẫu; có thể thử thêm `task-type` riêng cho câu hỏi và tài liệu.
- Text từ PDF có nhiều khoảng trắng thừa, phải chuẩn hóa (T030).
