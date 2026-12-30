# Quyết định kỹ thuật và giới hạn (T087)

Mỗi mục: chọn gì, vì sao, đánh đổi gì. Số đo nằm ở tài liệu được dẫn.

## Đọc tài liệu và chia đoạn
**Đoạn không bao giờ vắt qua hai trang.** Trích dẫn cần số trang chắc chắn đúng, nên số trang gắn với đoạn ngay lúc chia và
được đọc lại từ CSDL khi trả lời; model chỉ trả số thứ tự nguồn `[n]`. Đánh đổi: ý kéo dài qua hai trang bị chia đôi.

**Đoạn tối đa 2.400 ký tự (khoảng 600 token), chồng lấn 240 ký tự.** Tự viết `Chunker` vì `TokenTextSplitter` của Spring AI
không hỗ trợ chồng lấn. Header và footer lặp lại ở nhiều trang bị bỏ trước khi chia.

**Word đổi sang PDF bằng LibreOffice.** File Word không có số trang cố định. Đổi sang PDF thì trình xem, số trang và phần xử
lý phía sau dùng chung một đường. Đánh đổi: thêm một chương trình lớn đọc file không tin cậy, xem [bảo mật](05-bao-mat.md).

## Truy xuất
**Vector nằm trong MySQL, cosine tính trong Java.** Phạm vi tìm luôn là tài liệu của một người dùng, nên không cần thêm một
CSDL vector phải vận hành, sao lưu và đồng bộ. Vector đọc rồi được giữ trong bộ nhớ (Caffeine). Truy xuất nằm sau interface
`RetrievalService` để đổi được. Số đo: [Hỏi đáp RAG](04-rag.md).

**Cache khóa theo dấu phiên bản, không xóa chủ động.** Mỗi câu hỏi đọc lại id lớn nhất và số đoạn của tài liệu. Xử lý lại thì
dấu đổi và bản cũ tự hết dùng, nên không có đường nào quên xóa cache.

**Ngưỡng cosine quyết định có trả lời hay không, từ khóa chỉ xếp lại.** Không đoạn nào đạt 0,55 thì trả "không tìm thấy" mà
không gọi model. Trộn thứ hạng kiểu RRF đã đo và cho kết quả kém hơn trên bộ câu hỏi của dự án:
[Đánh giá](06-danh-gia-rag.md).

## Gọi model
**Tự ghép prompt thay vì dùng advisor của Spring AI**, vì các advisor đó cần `VectorStore`, và cần kiểm soát lúc nào không
gọi model. Nội dung tài liệu nằm trong thẻ dữ liệu riêng, kèm quy tắc bỏ qua mọi chỉ dẫn trong đó.

**Trả lời dạng dòng gọi thẳng client Gemini.** `ChatModel.stream` của Spring AI 1.1.8 gom hết rồi mới phát, và hủy thì không
đóng kết nối.

**Trừ hạn mức trước khi gọi, hoàn lại khi lỗi**, để nhiều request song song không vượt hạn mức. Đếm ở bảng riêng
`ai_daily_usage`, vì `ai_usage_logs` ghi từng lần gọi model (một bản tóm tắt dài gồm nhiều lần).

## Dữ liệu và đồng thời
**Mọi thao tác ghi khóa dòng người dùng trước tiên.** Hạn mức dung lượng, giới hạn 50 danh mục và tag tự sinh, tự mất đều là
kiểm tra rồi mới ghi. Một thứ tự khóa duy nhất cũng tránh deadlock giữa sửa, xóa và xử lý nền. Đánh đổi: các thao tác ghi của
cùng một người dùng chạy lần lượt.

**Xử lý tài liệu bằng thread pool trong ứng dụng, không dùng hàng đợi ngoài.** Đủ cho một máy chủ. Tắt giữa chừng thì tài liệu
kẹt được chuyển thành lỗi `INTERRUPTED` để người dùng bấm xử lý lại.

**Trích dẫn chép lại số trang và đoạn trích**, không trỏ tới đoạn gốc, để xử lý lại tài liệu không làm mất nguồn của câu cũ.

**Tài nguyên của người khác trả 404, không phải 403**, để không lộ id nào tồn tại.

## Đăng nhập
**Access token chỉ nằm trong bộ nhớ trang, refresh token trong cookie `HttpOnly`, `SameSite=Strict`.** Mã độc chạy trong
trang không đọc được refresh token. Refresh token đổi mới sau mỗi lần dùng và CSDL chỉ lưu SHA-256.

## Giới hạn hiện tại
- Bản scan chỉ đọc được khi chạy bằng Docker, tối đa 50 trang; chữ viết tay không đọc được. PDF nhiều cột có thể bị trộn thứ tự dòng.
- Chạy một tiến trình backend: hàng đợi xử lý, tiến độ wiki và giới hạn tìm kiếm mỗi phút đều nằm trong bộ nhớ.
- FULLTEXT chậm dần theo toàn bộ dữ liệu, ước tính vượt 300 ms ở khoảng 12.000–15.000 đoạn.
- Bộ đánh giá chỉ có 20 câu trên 3 tài liệu, nên chỉ phát hiện được thay đổi lớn.
- Phụ thuộc một nhà cung cấp AI. Gói miễn phí của Gemini giới hạn số lượt mỗi ngày.
- Container đổi Word dùng chung cho mọi người dùng (không có mạng, xem docs/05).

**Nhận dạng chữ bằng OCRmyPDF, không gửi ảnh cho Gemini.** Gemini đọc được ảnh, nhưng như vậy phải gửi cả trang quét ra ngoài và không có vị trí từng chữ. OCRmyPDF chạy trong container không mạng và ghi lớp chữ ẩn đúng chỗ, nên trình xem, tìm kiếm và tô sáng nguồn dùng lại nguyên code của PDF thường. `--redo-ocr` giữ chữ thật sẵn có; ngưỡng xoay trang hạ từ 14 xuống 5 vì trang ngược chỉ có vài dòng bị bỏ sót.
