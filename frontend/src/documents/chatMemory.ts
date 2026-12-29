/**
 * Trạng thái hỏi đáp giữ ngoài component để rời trang rồi quay lại vẫn còn. Khóa là mã tài liệu, hoặc số âm của mã
 * phiên nhiều tài liệu. Nằm riêng khỏi ChatPanel để đăng xuất dọn được mà không phải tải cả khung chat.
 */

/** Phiên đang xem của từng tài liệu. */
export const chosen = new Map<number, number>()
/** Câu đang chờ trả lời. */
export const questions = new Map<number, string>()
/** Phần trả lời đã nhận. */
export const partials = new Map<number, string>()
/** Nút dừng của câu đang chờ. */
export const stops = new Map<number, AbortController>()
/** Dừng hoặc đứt dòng: máy chủ có thể đã lưu. Giữ câu hỏi và mã tin nhắn mới nhất lúc gửi để đối chiếu. */
export const unsure = new Map<number, { question: string; after: number }>()
/** Câu bị lỗi hoặc bị dừng, còn gửi lại được. */
export const failed = new Map<number, { question: string; message: string }>()

/** Đăng xuất: hủy câu đang trả lời, quên mọi thứ của người vừa dùng. */
export function forgetChats() {
  const running = [...stops.values()]
  // Xóa trước khi hủy: câu bị hủy thấy mình không còn trong `stops` thì không ghi gì lại nữa
  for (const memory of [chosen, questions, partials, stops, unsure, failed]) memory.clear()
  running.forEach((stop) => stop.abort())
}
