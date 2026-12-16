# Rà soát bảo mật MVP (T061, 16/12/2026)

| Hạng mục | Kết quả | Cách kiểm |
|---|---|---|
| Chỉ chủ sở hữu truy cập được tài nguyên (khác người trả 404) | Đạt | `OwnershipService`; test HTTP chéo người dùng cho tài liệu, file, danh mục, tóm tắt, chat, xử lý lại, ảnh đại diện |
| Upload chỉ nhận PDF | Đạt | Kiểm cả đuôi `.pdf` và 4 byte đầu `%PDF`, giới hạn 20 MB |
| Không lộ đường dẫn file | Đạt | DTO không có `storagePath`, SHA-256 |
| CORS | Đạt | Không bật CORS; frontend gọi cùng origin qua proxy |
| Không có secret trong repo, kể cả lịch sử | Đạt | Không commit `.env`; không có chuỗi dạng API key Google; `JWT_SECRET` không có trong lịch sử |
| Log không chứa nội dung tài liệu, câu hỏi, token | Đạt | Rà các lệnh log |
| Frontend | Đạt | Access token chỉ trong bộ nhớ; không `dangerouslySetInnerHTML`; bỏ ảnh và liên kết trong câu trả lời AI; `npm audit` 0 lỗ hổng |

## Còn mở (chưa sửa)
- Swagger (`/swagger-ui`, `/v3/api-docs`) công khai ở mọi profile. Khi triển khai ra Internet nên tắt.
- Đăng ký không giới hạn tần suất (đăng nhập thì có khóa).
- PDF trả inline chưa có `Content-Security-Policy: sandbox` (ghi từ T026).
- Mật khẩu MySQL dev trên máy là từ phổ thông; không đẩy lên repo nhưng khi triển khai phải đặt mật khẩu mạnh.
- Chưa quét lỗ hổng thư viện Java.
