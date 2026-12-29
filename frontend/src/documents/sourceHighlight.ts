const MIN_LENGTH = 4

/** Bỏ hoa thường, mọi khoảng trắng và dạng Unicode: chữ Việt trong PDF đổi từ Word hay bị tách ("chấ m dứ t"). */
export function normalize(text: string): string {
  return text.normalize('NFC').toLowerCase().replace(/\s+/g, '')
}

const ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
const escapeHtml = (text: string) => text.replace(/[&<>"']/g, (c) => ESCAPES[c])

/** Phần chung ở rìa đoạn trích phải dài cỡ này mới tô, kẻo vài chữ tình cờ trùng cũng sáng. */
const MIN_EDGE = 8

/** Phần của `key` thuộc đoạn trích khi dòng chỉ chứa phần đầu, phần cuối hoặc trọn đoạn trích: [từ, đến) hoặc null. */
function edgeRange(key: string, excerpt: string): [number, number] | null {
  if (excerpt.length < MIN_EDGE) return null
  const at = key.indexOf(excerpt)
  if (at >= 0) return [at, at + excerpt.length]
  for (let n = Math.min(key.length, excerpt.length); n >= MIN_EDGE; n--) {
    if (key.endsWith(excerpt.slice(0, n))) return [key.length - n, key.length]
    if (key.startsWith(excerpt.slice(-n))) return [0, n]
  }
  return null
}

/**
 * Cho customTextRenderer của react-pdf (kết quả được gán vào innerHTML nên phải thoát HTML): tô cả đoạn chữ nếu nó
 * nằm trọn trong đoạn trích. Đoạn trích bắt đầu ở đầu câu, thường là giữa một dòng PDF, nên dòng ở rìa được tô một phần.
 * Đoạn quá ngắn không tô, kẻo tô nhầm các từ phổ biến khắp trang.
 */
export function highlightItem(text: string, normalizedExcerpt: string): string {
  const key = normalize(text)
  if (key.length >= MIN_LENGTH && normalizedExcerpt.includes(key)) return `<mark>${escapeHtml(text)}</mark>`
  // Chuẩn hóa từng ký tự (kèm dấu tổ hợp) để biết vị trí trong chữ chuẩn hóa ứng với đâu trong chữ gốc
  const cells = text.match(/\P{M}\p{M}*|\p{M}+/gu) ?? []
  const range = edgeRange(cells.map(normalize).join(''), normalizedExcerpt)
  if (!range) return escapeHtml(text)
  const parts = ['', '', '']
  let position = 0
  for (const cell of cells) {
    const length = normalize(cell).length
    const part = position >= range[1] ? 2 : position + length > range[0] ? 1 : 0
    parts[part] += cell
    position += length
  }
  const [before, marked, after] = parts.map(escapeHtml)
  return `${before}<mark>${marked}</mark>${after}`
}
