#!/bin/sh
# Chỉ bản HTTPS: nạp lại định kỳ để dùng chứng chỉ vừa gia hạn
[ -n "$DOMAIN" ] || exit 0
(while sleep 6h; do nginx -s reload; done) &
