# T019 – API xác thực (đã duyệt 15/12/2026)

**Mục đích:** người dùng đăng ký, đăng nhập, giữ phiên và đăng xuất (FR-AUTH-01..05, 07; US-01, US-02).
Hợp đồng API theo `docs/openapi.yaml`.

**Ngoài phạm vi:** `/profile`, đổi mật khẩu (T021), kiểm tra quyền sở hữu (T020), giao diện. Không đổi schema.

**Cách làm:** `AuthController` + `AuthService` trên `TokenService` sẵn có. Không dùng `AuthenticationManager`
/form login của Spring vì không hợp JWT và luật khóa theo email.

**Thiết kế**
- register: 201 `User`; email trùng (không phân biệt hoa thường) 409 `EMAIL_EXISTS`; mật khẩu ≥ 8 ký tự,
  có cả chữ và số, ≤ 72 byte (giới hạn BCrypt – đề xuất thêm, đã duyệt).
- login: 200 `{accessToken, expiresIn}` + cookie `refresh_token` (HttpOnly, SameSite=Strict, Path=/api/auth,
  7 ngày; `Secure` bật bằng cấu hình, mặc định tắt – đã duyệt). Sai thông tin 401 `INVALID_CREDENTIALS`.
- Khóa: 5 lần sai liên tiếp → 15 phút, lần kế tiếp 423 `ACCOUNT_LOCKED` kể cả đúng mật khẩu; đếm cả email
  không tồn tại; đăng nhập đúng thì xóa bộ đếm.
- refresh: đọc cookie, xoay vòng; 401 nếu không dùng được. logout: cần access token, thu hồi, xóa cookie, 204.
- /me: `{id, email, fullName, hasAvatar}`.

**Kiểm thử:** viết test trước (kế thừa `MySqlTest`), thêm Postman collection.
