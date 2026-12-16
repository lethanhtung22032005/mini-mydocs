# Đánh giá tóm tắt và hỏi đáp (T060, một phần T040) – 16/12/2026

## Cách đo
- 3 tài liệu học tiếng Nhật có lớp chữ (3, 10 và 16 trang), nội dung tiếng Việt và tiếng Nhật.
- Chat model `gemini-3.5-flash-lite` (đặt bằng `GEMINI_CHAT_MODEL`), embedding `gemini-embedding-001` 768 chiều, `top-k` 5, `min-score` 0.55.
- 20 câu hỏi tiếng Việt: 15 câu có đáp án trong tài liệu, 5 câu ngoài tài liệu.

## Kết quả hỏi đáp
| Chỉ số | Kết quả |
|---|---|
| Trả lời đúng (tính chung 20 câu) | 18/20 (90%) |
| Trích đúng trang (13 câu trong tài liệu trả lời đúng) | 13/13 |
| Câu ngoài tài liệu trả "không tìm thấy" | 5/5 |

Vượt ngưỡng 80% nên giữ nguyên top-k, kích thước chunk và prompt.

Hai câu sai:
- Ngày ghi kiểu Nhật `3 月 21 日` bị dịch thành "ngày 3 tháng 21" (đúng trang, sai nội dung).
- Một câu hỏi tiếng Việt về đoạn văn chỉ có tiếng Nhật bị trả "không tìm thấy"; chưa xác định do truy xuất hay do model.

## Tóm tắt
Cả 3 tài liệu tạo được tóm tắt đúng cấu trúc; đối chiếu nhanh số trang của các ý chính với chữ trong PDF thì khớp. T040 yêu cầu 5 tài liệu nên **chưa xong**.

## Lưu ý vận hành
`gemini-3.8-flash` (model mặc định) ở gói miễn phí chỉ cho **20 lượt/ngày**; vượt quá là mọi tóm tắt, hỏi đáp báo "AI đang bận". Muốn dùng thử nhiều thì đổi `GEMINI_CHAT_MODEL` sang bản flash-lite hoặc bật thanh toán.
