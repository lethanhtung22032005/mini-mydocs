#!/bin/sh
# Tạo tài khoản demo và tải tài liệu trong deploy/demo/ lên (FR-OPS-05). Chạy lại được: chỉ bù phần còn thiếu.
#   DEMO_PASSWORD=... sh deploy/demo.sh https://docs.example.com [email]
set -eu
url="${1:?thiếu địa chỉ, ví dụ https://docs.example.com}/api"
case "$url" in
    https://* | http://localhost*) ;;
    *) echo 'Chỉ gửi mật khẩu qua https://' >&2; exit 1 ;;
esac
email="${2:-demo@example.com}"
: "${DEMO_PASSWORD:?thiếu DEMO_PASSWORD (ít nhất 8 ký tự, có chữ và số)}"
case "$DEMO_PASSWORD$email" in *[\"\\]*) echo 'Email và mật khẩu không được có dấu " hoặc \' >&2; exit 1 ;; esac

# Nội dung gửi qua stdin để mật khẩu và token không hiện trong danh sách tiến trình
post() { curl -sS ${INSECURE:+-k} -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d @- "$url$1"; }

code=$(printf '{"email":"%s","password":"%s","fullName":"Demo"}' "$email" "$DEMO_PASSWORD" | post /auth/register)
case "$code" in
    201) echo "Đã tạo tài khoản $email" ;;
    409) echo "Tài khoản $email đã có" ;;
    *) echo "Đăng ký lỗi: HTTP $code" >&2; exit 1 ;;
esac

token=$(printf '{"email":"%s","password":"%s"}' "$email" "$DEMO_PASSWORD" |
    curl -sS ${INSECURE:+-k} -H 'Content-Type: application/json' -d @- "$url/auth/login" |
    sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
[ -n "$token" ] || { echo 'Không đăng nhập được: mật khẩu demo có thể đã bị đổi' >&2; exit 1; }

cd "$(dirname "$0")/demo"
for file in *; do
    code=$(printf 'header = "Authorization: Bearer %s"\n' "$token" |
        curl -sS ${INSECURE:+-k} -K - -o /dev/null -w '%{http_code}' -F "file=@\"$file\"" "$url/documents")
    case "$code" in
        201) echo "Đã tải lên: $file" ;;
        409) echo "Đã có sẵn: $file" ;;
        *) echo "Tải lên lỗi HTTP $code: $file" >&2; exit 1 ;;
    esac
done
