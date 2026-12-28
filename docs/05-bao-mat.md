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
- Swagger công khai ở profile mặc định và `dev`; profile `prod` đã tắt (T081).
- Đăng ký chỉ giới hạn tần suất ở Nginx bản production (T081); gọi thẳng backend thì không có giới hạn.
- PDF trả inline chưa có `Content-Security-Policy: sandbox` (ghi từ T026).
- Mật khẩu MySQL dev trên máy là từ phổ thông; không đẩy lên repo nhưng khi triển khai phải đặt mật khẩu mạnh.
- Chưa quét lỗ hổng thư viện Java.

## File Word (đổi bằng LibreOffice)

File Word của người dùng là dữ liệu không tin cậy được một chương trình lớn đọc trên máy chủ.

Đã làm: cắt liên kết ngoài và phần chèn dạng khác (`altChunk`) trong `.docx`; chặn file ODF đội lốt, ép đúng bộ đọc Word; mọi truy cập mạng của LibreOffice đi qua proxy không tồn tại; tắt macro; không truyền khóa API, mật khẩu cho tiến trình con; giới hạn thời gian, kích thước phần giải nén và PDF đầu ra. Các đường tấn công này có test trong `OfficeConverterAttackTest`.

Còn lại (chưa làm): LibreOffice chạy cùng container với backend, nên lỗ hổng của chính LibreOffice vẫn chạm được tới file người dùng và biến môi trường của backend; bản production giới hạn RAM và số tiến trình cho cả container backend (T081), chưa có giới hạn riêng cho LibreOffice; đường dẫn UNC trên Windows chưa được thử. Trước khi mở cho người lạ dùng nên tách việc đổi file sang container riêng không có mạng và không thấy thư mục lưu trữ.
