# Màu sắc, sáng/tối và ba ngôn ngữ (T099–T101)

**Vì sao:** người dùng thấy giao diện quá đơn giản, muốn có màu, chế độ sáng/tối và giao diện Việt, Anh, Nhật.
Ảnh mẫu Dashboard và trang giới thiệu đã được duyệt ngày 29/12/2026.

## Các hướng đã cân nhắc

- **A. Mỗi chức năng một màu, giữ indigo (đã chọn).** Màu mang thông tin: thấy tím là hỏi đáp, xanh ngọc là wiki.
- B. Chuyển sắc tím hồng: nổi bật nhưng màu chỉ để trang trí.
- C. Xanh ngọc và vàng: phải đổi nhận diện.

## T099: màu và sáng/tối

- Màu nằm ở `@theme` trong `index.css`, mỗi biến viết `light-dark(sáng, tối)`. Thang `slate` cũng có giá trị tối, nên
  class đang dùng tự đổi. `bg-white` chỉ còn dùng cho thứ luôn trắng; nền khung dùng `bg-surface`.
- Màu chức năng: `docs` xanh dương, `chat` tím, `wiki` xanh ngọc, `cats` cam, `sum` hồng; `ok`, `bad` cho trạng thái.
  Mỗi màu có bản `-soft` làm nền.
- Ba lựa chọn: theo máy (mặc định), sáng, tối. Lưu trong `localStorage` của trình duyệt, không lưu lên máy chủ.
  Một dòng script trong `index.html` đặt lựa chọn trước khi vẽ để trang không nháy sáng.
- Trang PDF, tờ giấy ở trang giới thiệu và bản in luôn nền trắng.
- Chữ đạt tương phản 4,5:1 ở cả hai chế độ, có test đọc thẳng `index.css`.
- Biểu đồ lượt dùng AI tách ba phần: câu hỏi, tóm tắt, trang wiki.

## T100: giao diện ba thứ tiếng

- Chọn ở header, trang giới thiệu, trang đăng nhập. Lần đầu theo ngôn ngữ trình duyệt, không khớp thì tiếng Việt.
- Lỗi từ máy chủ dịch ở frontend bằng cách tra đúng câu tiếng Việt máy chủ gửi về (`serverText`), không đổi API; câu lạ thì hiện nguyên văn. Tên tài liệu, danh mục và nội dung của người dùng không dịch. Khung trang wiki (tài liệu gốc, mục lục, số trang) theo ngôn ngữ AI như phần thân, vì được ghi cả vào file .md.

## T101: AI trả lời bằng tiếng Nhật

- Ngôn ngữ AI vẫn là cài đặt riêng (`vi`, `en`, thêm `ja`), không đi theo ngôn ngữ giao diện.

**Không làm:** chủ đề màu tùy chỉnh, ngôn ngữ thứ tư, dịch tài liệu của người dùng.
