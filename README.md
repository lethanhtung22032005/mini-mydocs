# Mini MyDocs – AI Document Assistant

Ứng dụng web quản lý tài liệu PDF cá nhân, có AI tóm tắt và hỏi đáp (RAG) kèm trích dẫn số trang.

> Đang phát triển. Hiện mới có khung backend và tài liệu thiết kế.

**Công nghệ:** Java 21, Spring Boot 3, Spring AI + Google Gemini, MySQL 8, React + Vite + Tailwind CSS, Docker.

## Tài liệu
- [Kiến trúc](docs/01-kien-truc.md)
- [Cơ sở dữ liệu](docs/02-co-so-du-lieu.md)
- [API (OpenAPI)](docs/openapi.yaml)
- [Cấu trúc backend và quy ước](docs/03-kien-truc-backend.md)

## Chạy ở máy (dev)

Cần Docker, Java 21, Maven.

1. Sao chép `.env.example` thành `.env` rồi điền mật khẩu.
2. `docker compose -f docker-compose.dev.yml up -d --wait` (MySQL ở cổng 3308, đổi bằng `DB_PORT`).
3. `cd backend && mvn package`
4. `java -jar target/mini-mydocs.jar --spring.profiles.active=dev`

Kiểm tra: http://localhost:8080/actuator/health và http://localhost:8080/swagger-ui.html

## Chạy test backend

```bash
cd backend
mvn test
```
