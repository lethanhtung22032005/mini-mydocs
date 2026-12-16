# Mini MyDocs – AI Document Assistant

Ứng dụng web quản lý tài liệu PDF cá nhân, có AI tóm tắt và hỏi đáp (RAG) kèm trích dẫn số trang.

> Đang phát triển. Backend đã có: đăng nhập, quản lý tài liệu và danh mục, xử lý PDF, tóm tắt và hỏi đáp kèm số trang.
> Giao diện web chưa làm.

**Công nghệ:** Java 21, Spring Boot 3, Spring AI + Google Gemini, MySQL 8, React + Vite + Tailwind CSS, Docker.

## Tài liệu
- [Kiến trúc](docs/01-kien-truc.md)
- [Cơ sở dữ liệu](docs/02-co-so-du-lieu.md)
- [API (OpenAPI)](docs/openapi.yaml)
- [Cấu trúc backend và quy ước](docs/03-kien-truc-backend.md)
- [Hỏi đáp RAG](docs/04-rag.md)

## Chạy ở máy (dev)

Cần Java 21, Maven, MySQL 8. Docker dùng để chạy test (Testcontainers) và, nếu không cài MySQL, để chạy MySQL.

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
| `STORAGE_DIR` | không | Nơi lưu PDF, mặc định `../storage` **tính theo thư mục đang chạy** |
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
