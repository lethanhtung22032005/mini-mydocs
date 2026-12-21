const MIN_LENGTH = 4

/** Bỏ hoa thường, mọi khoảng trắng và dạng Unicode: chữ Việt trong PDF đổi từ Word hay bị tách ("chấ m dứ t"). */
export function normalize(text: string): string {
  return text.normalize('NFC').toLowerCase().replace(/\s+/g, '')
}

const ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
const escapeHtml = (text: string) => text.replace(/[&<>"']/g, (c) => ESCAPES[c])

/**
 * Cho customTextRenderer của react-pdf (kết quả được gán vào innerHTML nên phải thoát HTML): tô cả đoạn chữ nếu nó
 * nằm trọn trong đoạn trích. Đoạn quá ngắn không tô, kẻo tô nhầm các từ phổ biến khắp trang.
 */
export function highlightItem(text: string, normalizedExcerpt: string): string {
  const key = normalize(text)
  const html = escapeHtml(text)
  return key.length >= MIN_LENGTH && normalizedExcerpt.includes(key) ? `<mark>${html}</mark>` : html
}
