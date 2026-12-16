import type { Summary } from './summaryTypes'

export type Sheet = { title: string; heading: string; summary: Summary }

const created = (s: Summary) => new Date(s.createdAt).toLocaleString('vi-VN')

/** Chữ do AI viết chỉ là chữ: không được thành tiêu đề, liên kết, ảnh hay thẻ HTML. */
const plain = (text: string) =>
  text
    .replace(/\s+/g, ' ')
    .trim()
    .replace(/[\\`*_[\]<>#|~]/g, '\\$&')
    // đầu đoạn không được thành danh sách hay đường kẻ
    .replace(/^[-+=]/, '\\$&')
    .replace(/^(\d+)([.)])/, '$1\\$2')
    // ký tự vô hình để trình xem không tự biến địa chỉ, email thành liên kết
    .replace(/:\/\//g, ':\u200B//')
    .replace(/www\./gi, (www) => `${www.slice(0, 3)}\u200B.`)
    .replace(/@/g, '\u200B@')

const points = (s: Summary) => (s.keyPoints.some((k) => k.answer) ? 'Câu hỏi' : 'Ý chính')

export function toMarkdown({ title, heading, summary }: Sheet) {
  const items = summary.keyPoints.map(({ point, pages, answer }) => {
    const at = pages.length ? ` (trang ${pages.join(', ')})` : ''
    return `- ${plain(point)}${at}` + (answer ? `\n  - Đáp án: ${plain(answer)}` : '')
  })
  return [
    `# ${plain(title)}`,
    `${heading} · tạo lúc ${created(summary)}`,
    plain(summary.overview),
    `## ${points(summary)}`,
    items.join('\n'),
    `Từ khóa: ${summary.keywords.map(plain).join(', ')}`,
    '',
  ].join('\n\n')
}

export const fileName = (title: string) =>
  `${title
    .replace(/\.(pdf|docx?)$/i, '')
    // eslint-disable-next-line no-control-regex
    .replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')
    .slice(0, 100)} - tom-tat.md`

export function downloadMarkdown(sheet: Sheet) {
  const url = URL.createObjectURL(new Blob([toMarkdown(sheet)], { type: 'text/markdown;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = fileName(sheet.title)
  link.click()
  URL.revokeObjectURL(url)
}

const element = (tag: string, text = '', ...children: Node[]) => {
  const node = document.createElement(tag)
  node.textContent = text
  node.append(...children)
  return node
}

export const removePrintSheet = () => document.querySelectorAll('.print-sheet').forEach((old) => old.remove())

/** PDF qua hộp thoại in của trình duyệt ("Lưu dưới dạng PDF"): đủ mọi chữ mà không cần đóng gói font. */
export function printSummary({ title, heading, summary }: Sheet) {
  removePrintSheet()
  const items = summary.keyPoints.map(({ point, pages, answer }) => {
    const item = element('li', pages.length ? `${point} (trang ${pages.join(', ')})` : point)
    if (answer) item.append(element('div', `Đáp án: ${answer}`))
    return item
  })
  const sheet = element(
    'article',
    '',
    element('h1', title),
    element('p', `${heading} · tạo lúc ${created(summary)}`),
    element('p', summary.overview),
    element('h2', points(summary)),
    element('ul', '', ...items),
    element('p', `Từ khóa: ${summary.keywords.join(', ')}`),
  )
  sheet.className = 'print-sheet'
  document.body.append(sheet)
  // không xóa ngay: trên điện thoại print() trả về trước khi in xong
  window.addEventListener('afterprint', () => sheet.remove(), { once: true })
  window.print()
}
