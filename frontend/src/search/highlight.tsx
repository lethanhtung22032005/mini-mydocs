import type { ReactNode } from 'react'

const escape = (word: string) => word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

/** Tô đậm từng từ của câu tìm kiếm trong đoạn trích; từ khóa là chữ thường chứ không phải biểu thức chính quy. */
export function highlight(text: string, query: string): ReactNode[] {
  const words = [...new Set(query.split(/\s+/).filter(Boolean))].sort((a, b) => b.length - a.length)
  if (words.length === 0) return [text]
  const pattern = new RegExp(`(${words.map(escape).join('|')})`, 'giu')
  return text.split(pattern).map((part, i) => (i % 2 === 1 ? <mark key={i}>{part}</mark> : part))
}
