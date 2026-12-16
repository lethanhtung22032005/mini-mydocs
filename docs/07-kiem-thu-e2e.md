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
Thấy một lần: A đăng xuất, bấm quay lại, rồi B đăng nhập trên cùng tab thì B được đưa tới đường dẫn tài liệu của A (chỉ thấy "Không tìm thấy", không lộ dữ liệu). Chưa tái hiện riêng.
