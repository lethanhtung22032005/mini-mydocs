# T021 – API Profile/Settings (đã duyệt 15/12/2026)

Theo `docs/openapi.yaml` (/profile) và FR-PRF-01..04, US-04..06.

- GET /api/profile: thông tin + `aiLanguage`, `usedBytes`, `quotaBytes` (`app.storage.quota-bytes`, 500 MB).
- PUT /api/profile: sửa từng phần `fullName` (không trống, ≤ 100), `aiLanguage` (vi|en). Email không sửa.
- PUT /api/profile/password: cần mật khẩu hiện tại đúng (400 `details.currentPassword`), mật khẩu mới theo
  FR-AUTH-01 và ≤ 72 byte; thu hồi mọi refresh token khác (giữ phiên đang dùng nhận bằng cookie; không cookie thì
  thu hồi hết). Nhập sai mật khẩu hiện tại dùng chung cơ chế khóa 5 lần/15 phút của đăng nhập nhưng khóa riêng
  (khóa "pw:{userId}" trong `login_attempts`), trả 423 `PASSWORD_ATTEMPTS_LOCKED`; không khóa đăng nhập của nạn nhân.
- POST /api/profile/avatar: JPG/PNG ≤ 2 MB, kiểm tra magic bytes (bỏ qua đuôi, content-type), sai thì 400 và ảnh
  cũ giữ nguyên. Ghi file mới → cập nhật DB → xóa file cũ.
- GET /api/profile/avatar: Content-Type theo định dạng thật, `nosniff`, `Cache-Control: private, no-cache`; 404 khi chưa có.
- `StorageService.store(userId, content, extension)` mới; hàm cũ giữ nguyên (pdf).
- Ghi chú: mật khẩu cũ bị lộ qua access token bị đánh cắp là rủi ro đã được xử lý bằng khóa riêng ở trên.
