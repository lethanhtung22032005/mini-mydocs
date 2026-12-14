# Cấu trúc backend và quy ước (T011)

## Cây thư mục

```
mini-mydocs/
  backend/     Spring Boot
  frontend/    React + Vite
  docs/
  docker-compose.dev.yml
  .env.example
```

## Package (`com.minimydocs`)

```
auth/       đăng ký, đăng nhập, JWT, hồ sơ
document/   upload, quản lý, lưu file, xử lý PDF
category/
ai/         Spring AI, embedding, truy xuất, tóm tắt
chat/       phiên, tin nhắn, trích dẫn
dashboard/
common/     lỗi, cấu hình, tiện ích
```

Mỗi module gồm controller, service, repository, entity, dto.

## Quy ước code
- Controller không chứa nghiệp vụ. Không trả entity ra API, luôn dùng DTO (record).
- Mọi truy vấn dữ liệu người dùng lọc theo `userId` lấy từ token. Không thấy → 404.
- Thành công: trả thẳng DTO với mã HTTP đúng. Lỗi: `{code, message, details, timestamp}` từ một `GlobalExceptionHandler`.
  (Kế hoạch T016 ghi `ApiResponse<T>`; SRS 6.2 chỉ quy định định dạng lỗi nên không bọc response thành công.)
- Prompt nằm trong `resources/prompts/`, có phiên bản. Model, k, ngưỡng, kích thước chunk nằm trong `application.yml`.
- Secret chỉ qua biến môi trường. Log không chứa nội dung tài liệu, câu hỏi hay token.
- Comment và thông báo người dùng bằng tiếng Việt; tên class, biến bằng tiếng Anh.

## Git
- Nhánh `feature/T0xx-mo-ta`, gộp vào `main` qua PR tự review.
- Commit: `feat|fix|docs|test|refactor|chore: mô tả`.

## Test
- Unit test (JUnit 5 + Mockito) cho service; integration test (Testcontainers MySQL) cho pipeline và quyền sở hữu.
- Độ phủ dòng package service ≥ 60% (JaCoCo).

## Giao diện (T010)
Dùng thiết kế đã làm trên Stitch (project `2567415945076555323`) thay cho wireframe. Còn cần xác nhận: Settings/Profile, My Documents mobile, kết quả tìm kiếm ngữ nghĩa.
