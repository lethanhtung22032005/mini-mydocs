# Triển khai lên máy chủ có HTTPS (T081)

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
`git pull && dc up -d --build --wait`. Flyway tự nâng cấp CSDL; sao lưu trước khi cập nhật.

## Khác gì bản chạy trên máy
| Phần | Bản production |
|---|---|
| Cổng | 80 (chỉ chuyển hướng và kiểm tra của Let's Encrypt) và 443; gọi bằng IP hay tên miền khác thì đóng kết nối |
| HTTPS | TLS 1.2 trở lên, HTTP/2, HSTS 1 năm, cookie `Secure` |
| Chứng chỉ | Dịch vụ `certbot` thử gia hạn mỗi 12 giờ, Nginx nạp lại mỗi 6 giờ |
| Upload | Nginx chặn từ 21 MB, Spring từ 20 MB |
| Đăng ký | 5 lượt/phút mỗi địa chỉ IP, dồn tối đa 5 lượt |
| Swagger | Tắt (profile `prod`) |
| Container backend | Tối đa 2 GB RAM, 512 tiến trình, bỏ mọi capability |

HSTS làm trình duyệt chỉ chấp nhận HTTPS cho tên miền này trong 1 năm, nên chỉ bật khi chắc chắn giữ HTTPS.

## Đã thử tới đâu
Ngày 29/12/2026 đã chạy cả bộ trên máy dev với chứng chỉ tự ký, `DOMAIN=localhost`: chuyển hướng, header, cookie, giới hạn
upload và đăng ký, đổi file Word sang PDF trong container đã hạn quyền. Cấp, gia hạn và nạp lại chứng chỉ đã thử
với Pebble (CA thử nghiệm chạy trên máy), **chưa thử** với Let's Encrypt thật vì cần máy chủ và tên miền.
