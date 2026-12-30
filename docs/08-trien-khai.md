# Triển khai lên máy chủ có HTTPS (T081, T083)

Cần: máy chủ Linux có Docker (Compose từ 2.24.4 vì dùng `!override`), khuyên từ 4 GB RAM; tên miền đã trỏ về máy chủ; mở
cổng 80 và 443. Không mở cổng MySQL hay backend.
Tên miền chỉ nên có bản ghi A: mạng Docker mặc định chỉ có IPv4, khách IPv6 (bản ghi AAAA) sẽ bị tính chung một địa chỉ khi
giới hạn đăng ký.

## Lần đầu
1. Lấy mã nguồn, sao chép `.env.example` thành `.env` rồi điền:
   - `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `JWT_SECRET`: mỗi giá trị tạo riêng bằng `openssl rand -hex 32`;
   - `GEMINI_API_KEY`, `DOMAIN`, `ACME_EMAIL`.

   Sau đó `chmod 600 .env`.
2. Đặt tên ngắn cho lệnh: `alias dc='docker compose -f docker-compose.yml -f docker-compose.prod.yml'`
3. Lấy chứng chỉ Let's Encrypt, khi cổng 80 còn trống: `dc run --rm --service-ports certbot-init`
   Lỡ chạy bước 4 trước thì Nginx khởi động lại liên tục vì thiếu chứng chỉ và giữ cổng 80: `dc stop frontend` rồi làm lại.
4. `dc up -d --build --wait`, rồi mở `https://<DOMAIN>`.

Nên thử bước 3 trước với máy chủ thử của Let's Encrypt, vì cấp hỏng nhiều lần sẽ bị khóa tạm:
`dc run --rm --service-ports certbot-init certonly --standalone --dry-run --agree-tos -m <email> -d <DOMAIN>`

## Cập nhật
`git pull && dc up -d --build --wait`. Flyway tự nâng cấp CSDL nên hãy sao lưu ngay trước khi cập nhật (lệnh ở dưới).
Chạy thêm `dc restart backup` để dịch vụ sao lưu dùng script mới.

Muốn quay lại bản cũ: `dc stop backend`, khôi phục bản sao lưu trước khi cập nhật, `git checkout <commit cũ>`, rồi
`dc up -d --build --wait`. Chỉ khôi phục mà vẫn chạy mã mới thì Flyway lại nâng cấp CSDL.

## Sao lưu và khôi phục (T083)
Dịch vụ `backup` mỗi ngày ghi một bản vào `./backups/<ngày>/` (đổi bằng `BACKUP_DIR`), gồm `db.sql.gz` và `storage.tar`, giữ
7 bản mới nhất. Quá 26 giờ không có bản mới thì `dc ps` báo `unhealthy`; xem lý do bằng `dc logs backup`.

- Sao lưu ngay (đè bản của hôm nay): `dc exec backup sh /deploy/backup.sh once`
- Khôi phục, **thay toàn bộ dữ liệu hiện có**: `dc stop backend`, `dc run --rm restore 2026-12-29`, rồi `dc up -d --wait`.
  File sao lưu hỏng hoặc backend còn chạy thì lệnh dừng trước khi xóa dữ liệu cũ. Lệnh bị ngắt giữa chừng thì chạy lại
  đúng lệnh đó, đừng bật backend khi chưa thấy "Đã khôi phục".

Bản sao nằm cùng máy chủ nên không cứu được khi hỏng ổ đĩa: hãy chép `backups/` sang nơi khác, ví dụ `rsync` mỗi đêm từ máy
khác. File chứa toàn bộ dữ liệu người dùng và không được mã hóa. Chỉ root đọc được
chúng nên `rsync` cũng phải chạy bằng root. Mỗi bản là một bản đầy đủ và bản mới ghi xong mới xóa bản cũ, nên cần chỗ trống
gấp khoảng 9 lần dung lượng file đang lưu; tốt nhất đặt `BACKUP_DIR` ở ổ khác với dữ liệu.

## Tài khoản demo
`read -rs DEMO_PASSWORD; export DEMO_PASSWORD` (để mật khẩu không nằm trong lịch sử lệnh), rồi
`sh deploy/demo.sh https://<DOMAIN>` tạo `demo@example.com` và tải các tài liệu mẫu trong
`deploy/demo/` (nội dung hư cấu). Chạy lại thì chỉ bù tài liệu bị xóa. Ai có mật khẩu demo cũng xóa được tài liệu và đổi được
mật khẩu của tài khoản này; hạn mức AI mỗi ngày tính chung cho mọi người dùng nó.

## Khác gì bản chạy trên máy
| Phần | Bản production |
|---|---|
| Cổng | 80 (chỉ chuyển hướng và kiểm tra của Let's Encrypt) và 443; gọi bằng IP hay tên miền khác thì đóng kết nối |
| HTTPS | TLS 1.2 trở lên, HTTP/2, HSTS 1 năm, cookie `Secure` |
| Chứng chỉ | Dịch vụ `certbot` thử gia hạn mỗi 12 giờ, Nginx nạp lại mỗi 6 giờ |
| Upload | Nginx chặn từ 21 MB, Spring từ 20 MB |
| Đăng ký | 5 lượt/phút mỗi địa chỉ IP, dồn tối đa 5 lượt |
| Swagger | Tắt (profile `prod`) |
| Container backend | Tối đa 1,5 GB RAM, 512 tiến trình, bỏ mọi capability |
| Container converter (LibreOffice, OCRmyPDF) | Không mạng, chỉ đọc, tối đa 1 GB RAM, 256 tiến trình |

HSTS làm trình duyệt chỉ chấp nhận HTTPS cho tên miền này trong 1 năm, nên chỉ bật khi chắc chắn giữ HTTPS.

## Đã thử tới đâu
Ngày 29/12/2026 đã chạy cả bộ trên máy dev với chứng chỉ tự ký, `DOMAIN=localhost`: chuyển hướng, header, cookie, giới hạn
upload và đăng ký, đổi file Word sang PDF trong container đã hạn quyền. Cấp, gia hạn và nạp lại chứng chỉ đã thử
với Pebble (CA thử nghiệm chạy trên máy), **chưa thử** với Let's Encrypt thật vì cần máy chủ và tên miền.
