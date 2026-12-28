#!/bin/sh
# Sao lưu CSDL và thư mục file mỗi ngày (FR-OPS-05), giữ KEEP bản mới nhất. Chạy trong container `backup`.
#   backup.sh        lặp mãi, mỗi ngày một bản
#   backup.sh once   sao lưu ngay, đè bản của hôm nay
set -eu
KEEP="${KEEP:-7}"
OUT=/backups
export MYSQL_PWD="$DB_PASSWORD"

tmp="$OUT/.dang-ghi"

# Thư mục tạm cũng là khóa: mkdir chỉ thành công với một lần chạy. Image không có flock, và PID không dùng được vì
# `run` và `exec` nằm ở hai container. Không file nào được ghi trong 5 phút thì coi là lần trước đã bị tắt ngang.
backup() {
    if [ -d "$tmp" ] && [ -z "$(find "$tmp" -mmin -5)" ]; then
        rm -rf "$tmp"
    fi
    if ! mkdir "$tmp"; then
        echo "Đang có lần sao lưu khác, hoặc lần trước vừa bị tắt ngang: thử lại sau 5 phút" >&2
        return 1
    fi
    if ! write_backup; then
        rm -rf "$tmp" # để lại file dở thì ổ đĩa đầy luôn cho cả MySQL
        return 1
    fi
}

write_backup() {
    day=$(date +%F)
    # CSDL trước, file sau: file tải lên giữa hai bước chỉ là phần thừa. Tài liệu bị xóa đúng lúc đó thì bản ghi thiếu file.
    # Ghi ra file rồi mới nén, vì sh không biết lệnh đầu của ống dẫn có lỗi hay không.
    mysqldump -h mysql -u "$DB_USER" --single-transaction --no-tablespaces --hex-blob \
        --default-character-set=utf8mb4 "$DB_NAME" > "$tmp/db.sql" || return 1
    gzip "$tmp/db.sql" || return 1
    # tar trả 1 khi file đổi lúc đang đọc (người dùng vừa xóa tài liệu): bản sao lưu vẫn dùng được
    code=0
    tar -C /data/storage --numeric-owner -cf "$tmp/storage.tar" . || code=$?
    [ "$code" -le 1 ] || return 1
    rm -rf "${OUT:?}/$day"
    mv "$tmp" "$OUT/$day" || return 1 # chỉ bản ghi xong mới có tên ngày
    echo "Đã sao lưu $day: $(du -sh "$OUT/$day" | cut -f1)"
    ls -d "$OUT"/20??-??-?? | sort -r | tail -n +"$((KEEP + 1))" | while read -r old; do
        rm -rf "$old"
        echo "Đã xóa bản cũ $(basename "$old")"
    done
}

umask 077
if [ "${1:-}" = once ]; then
    backup
    exit
fi

trap 'exit 0' TERM INT
while :; do
    if [ ! -d "$OUT/$(date +%F)" ]; then
        backup || echo "LỖI: sao lưu $(date +%F) không thành công, thử lại sau 1 giờ" >&2
    fi
    sleep 3600 &
    wait $!
done
