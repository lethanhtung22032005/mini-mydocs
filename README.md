# Mini MyDocs – AI Document Assistant

Ứng dụng web quản lý tài liệu PDF cá nhân, có AI tóm tắt và hỏi đáp (RAG) kèm trích dẫn số trang.

> Đang phát triển. Hiện đã có khung backend, database và tài liệu thiết kế.

**Công nghệ:** Java 21, Spring Boot 3, Spring AI + Google Gemini, MySQL 8, React + Vite + Tailwind CSS, Docker.

## Tài liệu
- [Kiến trúc](docs/01-kien-truc.md)
- [Cơ sở dữ liệu](docs/02-co-so-du-lieu.md)
- [API (OpenAPI)](docs/openapi.yaml)
- [Cấu trúc backend và quy ước](docs/03-kien-truc-backend.md)

## Chạy ở máy (dev)

Cần Java 21, Maven, MySQL 8. Docker dùng để chạy test (Testcontainers) và, nếu không cài MySQL, để chạy MySQL.

1. Sao chép `.env.example` thành `.env` rồi điền mật khẩu.
2. Chọn một cách chạy MySQL:
   - **Docker:** `docker compose -f docker-compose.dev.yml up -d --wait` (cổng 3308; `DB_USER` không được là `root`).
   - **MySQL cài sẵn:** tạo database bằng `CREATE DATABASE minimydocs CHARACTER SET utf8mb4;`, rồi đặt `DB_PORT`, `DB_USER`, `DB_PASSWORD` trong `.env`. Bảng do Flyway tự tạo.
3. `cd backend && mvn package`
4. `java -jar target/mini-mydocs.jar --spring.profiles.active=dev`

Kiểm tra: http://localhost:8080/actuator/health và http://localhost:8080/swagger-ui.html

## Thử API bằng Postman

Import `postman/mini-mydocs-auth.postman_collection.json`, chạy các request theo thứ tự (backend phải đang chạy).
Hoặc: `npx newman run postman/mini-mydocs-auth.postman_collection.json`

## Chạy test backend

```bash
cd backend
mvn test
```
