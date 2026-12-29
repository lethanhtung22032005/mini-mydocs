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
Cả 3 tài liệu tạo được tóm tắt đúng cấu trúc; đối chiếu nhanh số trang của các ý chính với chữ trong PDF thì khớp. Hai tài liệu còn lại của T040 được đánh giá ngày 29/12/2026, xem mục cuối trang.

## Lưu ý vận hành
`gemini-3.8-flash` (model mặc định) ở gói miễn phí chỉ cho **20 lượt/ngày**; vượt quá là mọi tóm tắt, hỏi đáp báo "AI đang bận". Muốn dùng thử nhiều thì đổi `GEMINI_CHAT_MODEL` sang bản flash-lite hoặc bật thanh toán.

---

# Đánh giá RAG v2: tìm kiếm kết hợp (T079) – 29/12/2026

Cùng 3 tài liệu, 20 câu hỏi, chat model và ngưỡng như trên. Chạy qua API trên hai bản ứng dụng chỉ khác
`app.rag.keyword-weight` (0 = chỉ cosine, 0.05 = kết hợp FULLTEXT).

| Chỉ số | Tuần 12 | Chỉ cosine | Kết hợp |
|---|---|---|---|
| Trả lời đúng | 18/20 | 18/20 | 18/20 |
| Trích đúng trang (13 câu) | 13/13 | 13/13 | 13/13 |
| Câu ngoài tài liệu trả "không tìm thấy" | 5/5 | 5/5 | 5/5 |

Không kém tuần 12, nhưng **bộ câu này chưa cho thấy câu trả lời tốt lên**: đoạn đúng vốn đã nằm trong top-5. Khác biệt chỉ
thấy ở thứ hạng của trang đúng, và rất nhỏ. Bảng dưới tính trên 14 câu có đáp án (13 câu trả lời đúng ở trên, thêm câu
"ngày xuân phân": đúng trang nhưng model dịch sai ngày); "cả thư viện" là 3 tài liệu gộp lại:

| Cách xếp hạng (chỉ các đoạn đạt ngưỡng) | Một tài liệu: hạng 1 / MRR | Cả thư viện: hạng 1 / MRR |
|---|---|---|
| Chỉ cosine | 12/14, 0,929 | 12/14, 0,929 |
| Chỉ FULLTEXT | 8/14, 0,636 | 8/14, 0,636 |
| Trộn thứ hạng (RRF, k = 60) | 12/14, 0,929 | 10/14, 0,780 |
| **Cosine + 0,05 × điểm từ khóa** | **13/14, 0,964** | **12/14, 0,929** |
| Cosine + 0,1 × điểm từ khóa | 13/14, 0,964 | 11/14, 0,851 |

Vì vậy chọn cộng điểm với trọng số 0,05, không dùng RRF. Đây là bằng chứng "không kém", chưa phải "tốt hơn": chênh lệch chỉ
là 1 câu, trang đúng lấy từ kết quả tuần 12 nên hơi thiên về cosine, và trọng số được chọn trên chính bộ câu này.

Hai câu sai vẫn như tuần 12. Câu "kỳ nghỉ đông" nay đã rõ nguyên nhân: đoạn đúng nhất chỉ đạt cosine 0,546, ngay dưới
ngưỡng 0,55. Không hạ ngưỡng, vì câu ngoài tài liệu ("học phí khóa học") đã đạt tới 0,574.

---

# Đánh giá tóm tắt trên hai tài liệu còn lại (T040) – 29/12/2026

Chạy qua API trên ứng dụng thật, chat model `gemini-3.5-flash-lite`, kiểu `KEY_POINTS`, cả tài liệu. Đọc từng ý chính rồi
đối chiếu với chữ của các trang được trích.

| Tài liệu | Ngôn ngữ AI | Thời gian | Số ý | Ý đúng nội dung và đúng trang | Đúng ngôn ngữ |
|---|---|---|---|---|---|
| Slide Toán rời rạc, chương tối ưu (44 trang, tiếng Việt) | Tiếng Việt | 12,8 giây | 8 | 8/8 | Có |
| Đặc tả giao thức PTMP (15 trang, tiếng Anh) | Tiếng Việt | 3,2 giây | 10 | 10/10 | Có |
| Đặc tả giao thức PTMP (15 trang, tiếng Anh) | Tiếng Anh | 2,8 giây | 8 | 8/8 | Có |

Tài liệu 44 trang là tài liệu đầu tiên vượt 30 trang nên đi qua bước chia nhóm 15 trang rồi gộp; số trang sau khi gộp vẫn đúng.
Không thấy ý nào bịa.

Hạn chế:
- Ý chính của slide thiên về liệt kê chủ đề ("Trình bày bài toán…") hơn là nêu nội dung, ví dụ không nói cách tính cận.
- Bản tiếng Việt của PTMP bỏ sót mục 3.10 (giao tiếp giữa các ExApp, trang 15); bản tiếng Anh chỉ nhắc tới trong phần tổng quan.
- Mỗi bản chỉ tạo một lần và do AI đối chiếu với chữ trong PDF, chưa có người đọc lại, chưa đo độ ổn định giữa các lần tạo.

Đủ 5 tài liệu, giữ nguyên prompt.
