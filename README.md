# Mini MyDocs – AI Document Assistant

[![CI](https://github.com/lethanhtung22032005/mini-mydocs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/lethanhtung22032005/mini-mydocs/actions/workflows/ci.yml)

Ứng dụng web quản lý tài liệu PDF và Word cá nhân, có AI tóm tắt và hỏi đáp (RAG) kèm trích dẫn số trang.

![Trang chi tiết tài liệu: trình xem PDF và khung hỏi đáp](docs/images/chi-tiet.png)

| Dashboard | Tài liệu của tôi |
|---|---|
| ![Dashboard](docs/images/dashboard.png) | ![Danh sách tài liệu](docs/images/tai-lieu.png) |

## Tính năng
- Đăng ký, đăng nhập, hồ sơ và ảnh đại diện, đổi mật khẩu.
- Tải lên PDF hoặc Word `.docx`/`.doc` (kéo thả, nhiều file), tìm kiếm, lọc, danh mục có màu, xử lý lại khi lỗi.
- Xem tài liệu: chuyển trang, phóng to, nhảy tới trang, tải về bản gốc. File Word được đổi sang PDF để xem và trích số trang.
- Tóm tắt có cấu trúc: tổng quan, ý chính kèm số trang, từ khóa.
- Hỏi đáp trên từng tài liệu, mỗi câu trả lời kèm nguồn `[tài liệu – trang n]` và đoạn trích.
- Dashboard: số tài liệu, dung lượng, theo danh mục, hoạt động AI 30 ngày.

Giới hạn: PDF có lớp chữ (không đọc bản scan) hoặc Word, tối đa 20 MB và 300 trang mỗi file, 500 MB mỗi người dùng.

**Công nghệ:** Java 21, Spring Boot 3, Spring AI + Google Gemini, MySQL 8, React + Vite + Tailwind CSS, Docker.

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
| Tài liệu | `/documents`, `/documents/{id}`, `/documents/{id}/file`, `/documents/{id}/reprocess` |
| Danh mục | `/categories` |
| AI | `/documents/{id}/summary`, `/documents/{id}/chat`, `/chat/sessions/{sid}/messages` |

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
