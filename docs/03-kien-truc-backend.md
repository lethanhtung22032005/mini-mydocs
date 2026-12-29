# Cấu trúc backend và quy ước (T011)

## Cây thư mục

```
mini-mydocs/
  backend/     Spring Boot
  frontend/    React + Vite
  docs/
  deploy/      sao lưu, khôi phục, tài khoản demo
  docker-compose.yml, docker-compose.prod.yml, docker-compose.dev.yml
  .env.example
```

## Package (`com.minimydocs`)

```
auth/        đăng ký, đăng nhập, JWT, hồ sơ
document/    upload, danh sách, chi tiết, lưu file, chunk
tag/         tag của tài liệu
category/
processing/  xử lý nền: Word → PDF, trích chữ, chia chunk
rag/         truy xuất: cosine, từ khóa, cache vector
ai/          gọi Gemini: embedding, tóm tắt, trả lời, wiki; hạn mức và nhật ký
chat/        phiên, tin nhắn, trích dẫn, trả lời dạng dòng
search/      tìm kiếm toàn thư viện
wiki/        trang wiki, xuất .zip
dashboard/
common/      lỗi, bảo mật, quyền sở hữu, tiện ích
```

Mỗi module gồm controller, service, repository, entity, dto.

## Quy ước code
- Controller không chứa nghiệp vụ. Không trả entity ra API, luôn dùng DTO (record).
- Mọi truy vấn dữ liệu người dùng lọc theo `userId` lấy từ token. Không thấy → 404.
- Thành công: trả thẳng DTO với mã HTTP đúng. Lỗi: `{code, message, details, timestamp}` từ một `GlobalExceptionHandler`.
  (Kế hoạch T016 ghi `ApiResponse<T>`; SRS 6.2 chỉ quy định định dạng lỗi nên không bọc response thành công.)
- Prompt nằm trong lớp gọi model tương ứng ở `ai/` (`SummaryGenerator`, `AnswerGenerator`, `WikiGenerator`). Model, k, ngưỡng, kích thước chunk nằm trong `application.yml`.
- Secret chỉ qua biến môi trường. Log không chứa nội dung tài liệu, câu hỏi hay token.
- Comment và thông báo người dùng bằng tiếng Việt; tên class, biến bằng tiếng Anh.
- Thông báo gửi tới người dùng được frontend dịch theo đúng từng chữ (`frontend/src/i18n/messages.ts`): sửa hoặc thêm câu thì sửa cả ở đó.

## Git
- Nhánh `feature/T0xx-mo-ta`, gộp vào `main` qua PR tự review.
- Commit: `feat|fix|docs|test|refactor|chore: mô tả`.

## Test
- Unit test (JUnit 5 + Mockito) cho service; integration test (Testcontainers MySQL) cho pipeline và quyền sở hữu.
- `mvn verify` chạy toàn bộ; GitHub Actions chạy lại ở mỗi push vào `main` và mỗi pull request.

## Giao diện (T010)
Dùng thiết kế đã làm trên Stitch (project `2567415945076555323`) thay cho wireframe. Còn cần xác nhận: Settings/Profile, My Documents mobile, kết quả tìm kiếm ngữ nghĩa.
