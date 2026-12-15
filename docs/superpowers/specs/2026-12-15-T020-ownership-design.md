# T020 – Kiểm tra quyền sở hữu (đã duyệt 15/12/2026)

`common/OwnershipService` là cửa duy nhất để service lấy `Document`, `Category`, `ChatSession`, tin nhắn,
chunk, tóm tắt theo `userId` từ token. Của người khác hoặc không tồn tại đều ném `ApiException(NOT_FOUND)`.

- Repository chat/chunk chỉ còn truy vấn kèm `userId` (bỏ truy vấn theo id trần).
- `summary()`: NOT_FOUND nếu tài liệu không phải của mình; `Optional` rỗng nếu của mình nhưng chưa có tóm tắt.
- Test tích hợp hai người dùng: `OwnershipServiceTest`.
- Chưa có endpoint document/category/chat nên test HTTP 404 chéo người dùng (US-03.1) do từng task endpoint
  (T022–T025, chat) tự thêm.
