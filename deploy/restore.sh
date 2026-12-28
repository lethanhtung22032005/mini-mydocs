#!/bin/sh
# Khôi phục một bản sao lưu: thay TOÀN BỘ dữ liệu hiện có. Dừng backend trước (docs/08-trien-khai.md).
set -eu
day="${1:-}"
from="/backups/$day"
if [ -z "$day" ] || [ ! -f "$from/db.sql.gz" ] || [ ! -f "$from/storage.tar" ]; then
    echo "Cách dùng: restore <ngày>. Các bản đang có:" >&2
    ls /backups >&2
    exit 1
fi
# Kiểm tra cả hai file đọc được rồi mới xóa dữ liệu cũ
gzip -t "$from/db.sql.gz"
tar -tf "$from/storage.tar" > /dev/null

export MYSQL_PWD="$DB_PASSWORD"
sql() { mysql -h mysql -u "$DB_USER" --default-character-set=utf8mb4 "$@"; }
if [ "$(sql -N -e "SELECT COUNT(*) FROM information_schema.processlist WHERE db = '$DB_NAME'")" != 0 ]; then
    echo "CSDL đang được dùng: dừng backend trước, và đợi lần sao lưu đang chạy xong" >&2
    exit 1
fi
# Tạo lại cả CSDL: bảng do phiên bản mới hơn thêm vào không được sót lại
sql -e "DROP DATABASE \`$DB_NAME\`; CREATE DATABASE \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci"
gzip -dc "$from/db.sql.gz" | sql "$DB_NAME"
find /data/storage -mindepth 1 -delete
tar -C /data/storage --numeric-owner -xpf "$from/storage.tar"
echo "Đã khôi phục bản $day"
