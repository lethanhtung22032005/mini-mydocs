import { translate, type Key } from './i18n'
import { MESSAGES } from './messages'

/** Câu của máy chủ có kèm giá trị. */
const PATTERNS: [RegExp, Key][] = [
  [/^Khoảng trang phải nằm trong 1–(?<last>\d+)$/, 'Khoảng trang phải nằm trong 1–{last}'],
  [/^Số trang phải nằm trong 1–(?<last>\d+)$/, 'Số trang phải nằm trong 1–{last}'],
  [/^(?<n>\d+) tài liệu$/, '{n} tài liệu'],
  [/^Danh mục: (?<name>.+)$/s, 'Danh mục: {name}'],
]

/** Máy chủ trả lời bằng tiếng Việt, và câu tiếng Việt chính là khóa của bảng dịch. Câu lạ thì hiện nguyên văn. */
export function serverText(text: string) {
  if (Object.hasOwn(MESSAGES, text)) return translate(text as Key)
  for (const [pattern, key] of PATTERNS) {
    const match = pattern.exec(text)
    if (match) return translate(key, match.groups)
  }
  return text
}
