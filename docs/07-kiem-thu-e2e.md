# Kiểm thử đầu cuối (T059) – 16/12/2026

Chạy bằng Playwright trên trình duyệt thật, backend dev + Vite, hai tài khoản.

| Luồng | Kết quả |
|---|---|
| Đăng ký mật khẩu yếu bị báo lỗi | Đạt |
| Email trùng, khác hoa thường, bị từ chối (409) | Đạt |
| Sai mật khẩu: thông báo chung | Đạt |
| File không phải PDF bị từ chối | Đạt |
| Tải trùng file thì hỏi lại | Đạt |
| Xem PDF, tải lại trang vẫn giữ phiên | Đạt |
| Đổi mật khẩu: giữ phiên hiện tại, thu hồi phiên khác | Đạt |
| Đăng xuất rồi bấm quay lại không thấy dữ liệu | Đạt |
| Người khác mở URL tài liệu: "Không tìm thấy" | Đạt |
| Người khác không thấy tài liệu trong danh sách | Đạt |
| Đường dẫn lạ về Dashboard | Đạt |
| Xóa trắng tiêu đề bị báo lỗi | Đạt |
| Danh mục trùng tên bị từ chối (báo bằng toast) | Đạt |
| Xóa tài liệu có hỏi xác nhận, Hủy thì không xóa | Đạt |

Tóm tắt và hỏi đáp: xem `06-danh-gia-rag.md`.

## Lỗi tìm thấy
| Lỗi | Trạng thái |
|---|---|
| Trình xem PDF ở chế độ vừa chiều rộng còn thanh cuộn ngang thừa | Đã sửa |
| Trang "Không tìm thấy tài liệu" giữ tiêu đề tab của trang trước | Đã sửa |

## Cần xem thêm
Thấy một lần: A đăng xuất, bấm quay lại, rồi B đăng nhập trên cùng tab thì B được đưa tới đường dẫn tài liệu của A (chỉ thấy "Không tìm thấy", không lộ dữ liệu). **Đã sửa 29/12/2026:** trang được tải lại sau khi đăng xuất thì quên mất là vừa tự đăng xuất; có test ở `App.test.tsx`.

---

# Kiểm thử hồi quy MVP + Advanced (T085) – 29/12/2026

| Phần | Kết quả |
|---|---|
| Test backend (MySQL thật qua Testcontainers, LibreOffice thật) | 476/476, không bỏ qua test nào |
| Test frontend, lint, build | 207/207, sạch |
| Postman trên máy chủ thật | 49 request, 51 kiểm tra, 0 lỗi (chạy lại sau khi nâng Tomcat, Jackson) |
| Checklist E2E trên Chromium: 14 luồng, gồm hai tài khoản, tag, yêu thích | Đạt |
| 8 trang ở màn hình 360px không tràn ngang | Đạt |
| Tóm tắt, hỏi đáp, tìm kiếm với Gemini thật (`gemini-3.5-flash-lite`) | Chạy đúng trên 2 tài liệu mẫu |
| Bộ 20 câu đánh giá RAG | 18/20, đo ở T079; đầu vào gửi cho model không đổi từ đó |

Lần này không chạy lại luồng đổi mật khẩu và xóa trắng tiêu đề trên trình duyệt (vẫn có test tự động ở API). **Chưa kiểm thử
trên địa chỉ công khai** vì chưa có máy chủ.

## Lỗi tìm thấy
| Lỗi | Trạng thái |
|---|---|
| Đoạn trích nguồn luôn là 300 ký tự đầu của đoạn, nên phần tô sáng trong PDF thường không chứa câu trả lời (lệch US-23.1). Tìm kiếm cũng vậy | Đã sửa (T086): chọn phần khớp nhất với câu hỏi và câu trả lời, vẫn nguyên văn từ CSDL. Trích dẫn đã lưu trước đó giữ nguyên |
