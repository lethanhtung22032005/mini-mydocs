# Mini MyDocs – AI Document Assistant

[![CI](https://github.com/lethanhtung22032005/mini-mydocs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/lethanhtung22032005/mini-mydocs/actions/workflows/ci.yml)

Hỏi tài liệu PDF, Word của mình bằng tiếng Việt và kiểm tra được câu trả lời: mỗi ý kèm số trang, bấm vào nguồn thì mở đúng
trang và tô sáng đúng chỗ. Dự án cá nhân, một người làm từ yêu cầu, thiết kế, code đến kiểm thử.

![Hỏi về hợp đồng thuê nhà, bấm nguồn, trang PDF mở ra và tô sáng điều khoản](docs/images/hoi-dap.gif)

*Quay từ ứng dụng thật với tài liệu mẫu trong `deploy/demo/`.* **[Xem video demo 2 phút](https://youtu.be/weEs8n5SF5Q)**

| Tóm tắt có số trang | Tìm theo nội dung |
|---|---|
| ![Bản tóm tắt, mỗi ý chính kèm số trang](docs/images/tom-tat.png) | ![Kết quả tìm kiếm kèm trang và đoạn trích](docs/images/tim-kiem.png) |
| **Tài liệu, danh mục, tag** | **Dashboard, giao diện tối** |
| ![Danh sách tài liệu](docs/images/tai-lieu.png) | ![Dashboard ở giao diện tối](docs/images/dashboard.png) |

## Tính năng
- **Hỏi đáp có nguồn** trên một tài liệu, nhiều tài liệu, một danh mục hoặc cả thư viện. Chữ hiện dần, dừng được giữa chừng,
  lưu nhiều phiên. Không tìm thấy thông tin thì nói thẳng, không đoán.
- **Tóm tắt** bốn kiểu, cả tài liệu hoặc một khoảng trang, xuất Markdown và PDF.
- **Đọc PDF scan:** nhận dạng chữ tiếng Việt, Anh, Nhật ngay trên máy chủ; tìm kiếm và trích nguồn tô sáng đúng dòng trên ảnh quét.
- **Ôn tập bằng thẻ ghi nhớ:** AI đặt câu hỏi từ tài liệu, có trang nguồn; lịch lặp lại ngắt quãng, xuất cho Anki.
- **Tìm theo ý nghĩa** trên toàn thư viện, kết hợp từ khóa.
- **Wiki** tự viết từ tài liệu, có liên kết về trang gốc, xuất `.zip`.
- **Quản lý tài liệu:** tải lên nhiều file PDF, `.docx`, `.doc`; danh mục, tag, yêu thích; trình xem PDF ngay trong trang.
- **Hạn mức AI** mỗi ngày và thống kê lượt dùng, token.
- **Giao diện** sáng, tối hoặc theo máy; tiếng Việt, tiếng Anh, tiếng Nhật. AI trả lời bằng cả ba thứ tiếng, chọn riêng.

Giới hạn: tối đa 20 MB và 300 trang mỗi file (bản scan 50 trang, chỉ khi chạy bằng Docker), 500 MB mỗi người dùng.

## Bên trong
Java 21, Spring Boot 3, Spring AI với Google Gemini, MySQL 8, React, TypeScript, Tailwind CSS, Docker, Nginx.

```mermaid
flowchart LR
    U[Trình duyệt] --> N[Nginx]
    N --> B[Spring Boot]
    B --> DB[(MySQL<br/>dữ liệu và vector)]
    B --> LO[LibreOffice, Tesseract<br/>Word và bản scan sang PDF có chữ]
    B --> G[Gemini<br/>chat, embedding]
```

Vài điểm kỹ thuật, giải thích đầy đủ ở [Quyết định kỹ thuật](docs/09-quyet-dinh-ky-thuat.md):
- **Số trang không do model viết ra.** Mỗi đoạn văn nằm gọn trong một trang; model chỉ trả số thứ tự nguồn, còn số trang và
  đoạn trích đọc từ CSDL.
- **Không đủ liên quan thì không gọi model.** Câu ngoài tài liệu bị chặn ngay ở bước truy xuất.
- **File Word được coi là không đáng tin.** LibreOffice chạy ở container riêng không có mạng, không thấy
  file hay khóa bí mật; có test tấn công đi kèm.
- **Thao tác song song được thử thật** trên MySQL: hạn mức, trùng tên, xóa trong lúc đang xử lý.

### Kết quả đánh giá
20 câu hỏi tiếng Việt trên 3 tài liệu, 5 câu cố ý hỏi ngoài tài liệu, model `gemini-3.5-flash-lite`:

| Chỉ số | Kết quả |
|---|---|
| Trả lời đúng | 18/20 |
| Trích đúng trang, trong các câu trả lời đúng | 13/13 |
| Câu ngoài tài liệu trả "không tìm thấy" | 5/5 |

Bộ câu hỏi còn nhỏ. Cách đo và hai câu sai: [Đánh giá RAG](docs/06-danh-gia-rag.md).

## Tài liệu
- [Kiến trúc](docs/01-kien-truc.md)
- [Cơ sở dữ liệu](docs/02-co-so-du-lieu.md)
- [API (OpenAPI)](docs/openapi.yaml)
- [Cấu trúc backend và quy ước](docs/03-kien-truc-backend.md)
- [Hỏi đáp RAG](docs/04-rag.md)
- [Rà soát bảo mật](docs/05-bao-mat.md)
- [Đánh giá RAG](docs/06-danh-gia-rag.md)
- [Triển khai có HTTPS, sao lưu](docs/08-trien-khai.md)
- [Quyết định kỹ thuật và giới hạn](docs/09-quyet-dinh-ky-thuat.md)

## Chạy bằng Docker (khuyên dùng)

Chỉ cần Docker.

1. Sao chép `.env.example` thành `.env`, điền `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `JWT_SECRET` (ít nhất 32 byte) và `GEMINI_API_KEY`.
2. `docker compose up -d --build`
3. Mở http://localhost (đổi cổng bằng `WEB_PORT` trong `.env`).

Dữ liệu nằm trong volume nên còn nguyên sau `docker compose down` rồi `up` (đừng thêm `-v` nếu muốn giữ).

Biến môi trường đặt sẵn trong terminal được ưu tiên hơn `.env`: nếu máy đã có `GEMINI_API_KEY` thì container dùng khóa đó.

Cấu hình này chỉ nghe ở `127.0.0.1` và chạy HTTP. Đưa ra Internet thì dùng `docker-compose.prod.yml` theo [hướng dẫn triển khai](docs/08-trien-khai.md).

## Chạy ở máy (dev)

Cần Java 21, Maven, MySQL 8, và LibreOffice nếu muốn đọc file Word (Docker đã cài sẵn). Docker dùng để chạy test (Testcontainers) và, nếu không cài MySQL, để chạy MySQL.

1. Sao chép `.env.example` thành `.env` rồi điền mật khẩu.
2. Chọn một cách chạy MySQL:
   - **Docker:** `docker compose -f docker-compose.dev.yml up -d --wait` (cổng 3308; `DB_USER` không được là `root`).
   - **MySQL cài sẵn:** tạo database bằng `CREATE DATABASE minimydocs CHARACTER SET utf8mb4;`, rồi đặt `DB_PORT`, `DB_USER`, `DB_PASSWORD` trong `.env`. Bảng do Flyway tự tạo.
3. `cd backend && mvn package`
4. `java -jar target/mini-mydocs.jar --spring.profiles.active=dev`

Kiểm tra: http://localhost:8080/actuator/health và http://localhost:8080/swagger-ui.html

## Biến môi trường

| Biến | Bắt buộc | Ý nghĩa |
|---|---|---|
| `DB_NAME`, `DB_PORT`, `DB_USER`, `DB_PASSWORD` | có | Kết nối MySQL (`DB_ROOT_PASSWORD` chỉ cho Docker) |
| `JWT_SECRET` | có | Ít nhất 32 byte; thiếu thì ứng dụng không khởi động |
| `GEMINI_API_KEY` | không | Thiếu thì vẫn chạy được, nhưng tài liệu không xử lý xong và không có tóm tắt, hỏi đáp |
| `GEMINI_CHAT_MODEL` | không | Mặc định `gemini-3.8-flash` |
| `STORAGE_DIR` | không | Nơi lưu file, mặc định `../storage` **tính theo thư mục đang chạy** |
| `SOFFICE_PATH` | không | Đường dẫn LibreOffice (`soffice`); bỏ trống thì tự tìm. Thiếu thì file Word báo lỗi, PDF vẫn chạy |
| `COOKIE_SECURE` | không | `true` khi chạy sau HTTPS |

Lệnh `java -jar` không tự đọc `.env`; nạp biến trước khi chạy. Trên Git Bash, từ `backend/`:
`set -a && . ../.env && set +a`. Nếu chạy jar từ thư mục gốc dự án, đặt `STORAGE_DIR=./storage`.

Lưu ý: nội dung chữ của tài liệu, câu hỏi và vài tin nhắn gần nhất được gửi tới Google Gemini.

## API chính

| Nhóm | Đường dẫn (tiền tố `/api`) |
|---|---|
| Tài khoản | `/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/profile` |
| Tài liệu | `/documents`, `/documents/{id}`, `/documents/{id}/file`, `/documents/{id}/reprocess`, `/tags` |
| Danh mục | `/categories` |
| AI | `/documents/{id}/summary`, `/documents/{id}/chat`, `/chat/sessions/{sid}/messages`, `/search`, `/wiki`, `/ai-usage` |

Chi tiết xem Swagger UI khi chạy profile `dev`.

## Thử API bằng Postman

Import `postman/mini-mydocs-auth.postman_collection.json`, chạy các request theo thứ tự (backend phải đang chạy).
Hoặc, từ thư mục gốc dự án: `npx newman run postman/mini-mydocs-auth.postman_collection.json --working-dir .`
Đổi cổng: thêm `--env-var "baseUrl=http://localhost:8089/api"`.

## Chạy giao diện (dev)

Cần Node 24. Backend chạy trước.

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173
npm test && npm run lint && npm run build
```

Máy chủ dev chuyển tiếp `/api` tới `http://localhost:8080`; đổi bằng `API_TARGET` trong `frontend/.env.local`.

## Chạy test backend

```bash
cd backend
mvn test
```

## Giấy phép

[MIT](LICENSE)
