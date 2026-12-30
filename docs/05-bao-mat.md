# Rà soát bảo mật MVP (T061, 16/12/2026)

| Hạng mục | Kết quả | Cách kiểm |
|---|---|---|
| Chỉ chủ sở hữu truy cập được tài nguyên (khác người trả 404) | Đạt | `OwnershipService`; test HTTP chéo người dùng cho tài liệu, file, danh mục, tóm tắt, chat, xử lý lại, ảnh đại diện |
| Upload chỉ nhận PDF và Word (`.docx`, `.doc`) | Đạt | Kiểm cả đuôi file và 4 byte đầu (`FileKind`), giới hạn 20 MB; Word xem mục cuối |
| Không lộ đường dẫn file | Đạt | DTO không có `storagePath`, SHA-256 |
| CORS | Đạt | Không bật CORS; frontend gọi cùng origin qua proxy |
| Không có secret trong repo, kể cả lịch sử | Đạt | Không commit `.env`; không có chuỗi dạng API key Google; `JWT_SECRET` không có trong lịch sử |
| Log không chứa nội dung tài liệu, câu hỏi, token | Đạt | Rà các lệnh log |
| Frontend | Đạt | Access token chỉ trong bộ nhớ; không `dangerouslySetInnerHTML`; bỏ ảnh và liên kết trong câu trả lời AI; `npm audit` 0 lỗ hổng |

## Còn mở (chưa sửa)
- Swagger công khai ở profile mặc định và `dev`; profile `prod` đã tắt (T081).
- Đăng ký chỉ giới hạn tần suất ở Nginx bản production (T081); gọi thẳng backend thì không có giới hạn.
- Mật khẩu MySQL dev trên máy là từ phổ thông; không đẩy lên repo nhưng khi triển khai phải đặt mật khẩu mạnh.
- Spring Framework 6.2.19, Spring Security 6.5.11 và Spring Boot 3.5.16 là bản mới nhất của nhánh này trên Maven Central (29/12/2026); một số lỗ hổng mới chỉ có bản vá ở Spring 7 (xem mục dưới).

## Quét thư viện (29/12/2026)
Quét 169 thư viện Java (compile, runtime) bằng OSV và frontend bằng `npm audit` (0 lỗ hổng). Quét lại sau khi nâng: các thư viện đã nâng không còn lỗ hổng nào trong OSV.

- **Đã vá** bằng cách đặt phiên bản trong `backend/pom.xml`: Tomcat 10.1.63, Jackson 2.21.10, Log4j 2.25.6, commons-lang3 3.18.0, Guava 33.7.2-android.
- **Chưa có bản vá công khai cho Spring Boot 3.5**, chỉ có ở Spring 7 (Spring Boot 4). Đã đối chiếu từng mục với mã nguồn, chưa thấy đường nào chạm tới app:
  - SSE của router function và của view fragment, `XsltView`, bộ nối Jetty, `EndpointRequest`/`PathRequest`, `ELRequestMatcher`, `EscapedErrors`: app không dùng. Dòng chat dùng `SseEmitter`, chữ gửi đi được mã hóa JSON.
  - Danh sách phình khi gán tham số: cần gán tham số request vào đối tượng. Mọi controller chỉ nhận từng tham số rời hoặc body JSON, không có `@ModelAttribute`. **Thêm endpoint kiểu đó thì phải xem lại mục này.**
  - So sánh không cố định thời gian trong Spring Security: app chỉ dùng BCrypt và kiểm tra JWT, không dùng CSRF token, remember-me hay Basic.
  - Hai lỗi treo của Reactor (`bufferTimeout`, `windowTimeout`): không có lời gọi nào trong app, cũng không có trong 168 thư viện còn lại.
- `mcp-core` 0.18.3 đi kèm Spring AI: app không mở máy chủ MCP.

Khi Spring AI và Spring Boot 4 đủ ổn định thì nên nâng cả hai. File PDF gửi về trình duyệt kèm `Content-Security-Policy: sandbox`.

## File Word (đổi bằng LibreOffice)

File Word của người dùng là dữ liệu không tin cậy được một chương trình lớn đọc trên máy chủ.

Đã làm: cắt liên kết ngoài và phần chèn dạng khác (`altChunk`) trong `.docx`; chặn file ODF đội lốt, ép đúng bộ đọc Word; mọi truy cập mạng của LibreOffice đi qua proxy không tồn tại; tắt macro; không truyền khóa API, mật khẩu cho tiến trình con; giới hạn thời gian, kích thước phần giải nén và PDF đầu ra. Các đường tấn công này có test trong `OfficeConverterAttackTest`.

Khi chạy bằng Docker, LibreOffice ở container `converter` riêng (T103): không có mạng (`network_mode: none`), hệ thống file chỉ đọc, bỏ mọi capability, tối đa 1 GB RAM và 256 tiến trình, không thấy thư mục lưu trữ, CSDL hay biến môi trường của backend. Backend gửi file qua Unix socket trong volume dùng chung và không tin câu trả lời: giới hạn độ dài, thời gian, mã lỗi (`ConverterServerTest`).

Còn lại: container `converter` phục vụ mọi người dùng, nên nếu LibreOffice bị chiếm quyền thì kẻ tấn công có thể đọc các file Word được đổi sau đó cho tới khi container khởi động lại, nhưng không gửi được ra ngoài qua mạng. Chạy trực tiếp trên máy (không Docker) thì LibreOffice vẫn là tiến trình con của backend; đường dẫn UNC trên Windows chưa được thử.

## PDF scan (T105)
OCRmyPDF chạy trong cùng container `converter`, cùng các giới hạn như LibreOffice; bản scan không gửi ra ngoài, Gemini chỉ nhận chữ đã nhận dạng. Mỗi lúc một bản scan, ở luồng riêng để không chặn tài liệu khác, tối đa 50 trang, 10 phút, 40 megapixel mỗi ảnh. Đo ngày 30/12/2026: hai bản 50 trang màu 300 dpi gửi cùng lúc mất 124 giây, RAM cao nhất 583 MB, trong lúc đó vẫn đổi được 60 file Word.

Container cần `init: true`: LibreOffice bỏ lại tiến trình con, không ai thu dọn thì khoảng 50 file là chạm giới hạn 256 tiến trình. Volume chứa socket là tmpfs 1 MB nên không ghi đầy được đĩa máy chủ.
