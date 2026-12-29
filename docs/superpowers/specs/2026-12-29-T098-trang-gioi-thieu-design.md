# T098 – Trang giới thiệu cho người chưa đăng nhập

## Vì sao
Người mới mở web hiện bị đưa thẳng tới trang Đăng nhập nên không biết ứng dụng làm gì. Trang này cho họ thấy điểm chính
trong vài giây: hỏi tài liệu của mình và biết câu trả lời nằm ở trang nào.

## Mục tiêu và giới hạn
- Hiểu được ứng dụng ngay ở màn hình đầu, có nút Đăng ký, Đăng nhập, Xem mã nguồn.
- Chỉ nói những gì ứng dụng làm được: đọc PDF có lớp chữ và Word. Không vẽ cảnh đọc ảnh hay bản scan.
- Không gọi API hay Gemini, không thêm thư viện, không chép mã nguồn của mẫu tham khảo (repo này công khai).
- Không số liệu khách hàng, không lời khen giả.

## Cách làm đã xem xét
1. **Vạch quét tự viết, lấy ý tưởng từ mẫu Distill (đã chọn).** Nói đúng việc ứng dụng làm. Tốn công làm hiệu ứng.
2. Tiêu đề lớn và GIF có sẵn. Nhanh, ít ấn tượng.
3. Dùng nguyên mã nguồn mẫu. Điều khoản của họ cấm chia sẻ lại mã nguồn, không hợp với repo công khai.

## Trang gồm
1. **Đầu trang:** tên ứng dụng, Đăng nhập, Đăng ký.
2. **Màn hình đầu:** tiêu đề "Hỏi tài liệu của bạn. Biết câu trả lời nằm ở trang nào."; nút Dùng thử (tới Đăng ký) và Xem mã nguồn.
3. **Vạch quét:** các trang tài liệu chạy từ phải sang trái qua một vạch tím đứng yên. Bên phải vạch là trang giấy PDF/Word;
   bên trái, đúng chỗ đó, là chữ đã đọc kèm nhãn "trang n". Nội dung lấy từ hai tài liệu trong `deploy/demo/`, số trang đúng thật.
4. **Hỏi đáp mẫu:** một câu hỏi về hợp đồng, câu trả lời kèm nguồn, đoạn gốc được tô vàng. Ghi rõ là ví dụ.
5. **Bốn chức năng:** tóm tắt, hỏi đáp có nguồn, tìm theo ý nghĩa, wiki.
6. **Cuối trang:** định dạng nhận được (PDF có lớp chữ, .docx, .doc; tối đa 20 MB, 300 trang), liên kết mã nguồn.

## Hành vi
- `/` khi chưa có phiên: hiện trang này. Đã đăng nhập: Dashboard như cũ.
- Hết phiên, vừa tự đăng xuất, hoặc mở đường dẫn khác khi chưa đăng nhập: vẫn tới Đăng nhập như cũ (FR-UI-02).
- Hết phiên từ trước rồi mới mở lại `/` (không còn biết là hết hạn): hiện trang này. Đường dẫn không tồn tại: về `/`, nên cũng hiện trang này.
- Máy chủ không trả lời: `/` báo lỗi kết nối và nút Thử lại như các trang khác, vì chưa biết người mở có đang đăng nhập hay không.
- Hiệu ứng làm bằng CSS, có nút Tạm dừng. Máy bật giảm chuyển động thì đứng yên ở khung hình thấy rõ cả hai bên.
- Phần chuyển động ẩn với trình đọc màn hình, có một câu mô tả thay thế.
- Dùng được ở 360px, không tràn ngang.

## Kiểm thử
Test tự động cho điều hướng ở mục Hành vi và nút Tạm dừng; xem trên Chromium thật ở 1280px và 360px, cả khi giảm chuyển động;
một lượt review độc lập.

## Tài liệu kèm theo
SRS thêm FR-UI-06, Excel thêm T098.
