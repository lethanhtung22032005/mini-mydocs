import { afterEach, describe, expect, it, vi } from 'vitest'
import { fileName, printSummary, toMarkdown } from './exportSummary'

const sheet = {
  title: 'Giáo trình.pdf',
  heading: 'Câu hỏi ôn tập · trang 2–5',
  summary: {
    overview: 'Ôn <b>chương</b> 1\n# không phải tiêu đề',
    keyPoints: [{ point: 'Khóa chính là gì? ![x](http://xau)', pages: [2, 4], answer: 'Duy nhất' }],
    keywords: ['khóa', 'giao dịch'],
    createdAt: '2026-12-17T01:00:00Z',
  },
}

afterEach(() => {
  window.dispatchEvent(new Event('afterprint'))
  vi.restoreAllMocks()
})

describe('Xuất bản tóm tắt', () => {
  it('Markdown có tiêu đề tài liệu, ngày tạo, ý, trang, đáp án, từ khóa và không chứa mã từ AI', () => {
    const text = toMarkdown(sheet)
    expect(text).toContain('# Giáo trình.pdf\n')
    expect(text).toContain(
      `Câu hỏi ôn tập · trang 2–5 · tạo lúc ${new Date(sheet.summary.createdAt).toLocaleString('vi-VN')}`,
    )
    expect(text).toContain('## Câu hỏi')
    expect(text).toContain('(trang 2, 4)\n  - Đáp án: Duy nhất')
    expect(text).toContain('Từ khóa: khóa, giao dịch')
    expect(text).toContain('Ôn \\<b\\>chương\\</b\\> 1 \\# không phải tiêu đề')
    expect(text).toContain('!\\[x\\](http:\u200B//xau)')
  })

  it('chữ của AI không thành liên kết tự động và không phá cấu trúc file', () => {
    const made = (overview: string) => toMarkdown({ ...sheet, summary: { ...sheet.summary, overview } })
    const links = made('Xem http://xau.vn, https://a.b, www.xau.vn và ke@xau.vn')
    expect(links).not.toMatch(/:\/\/|www\.|e@x/)
    for (const [start, escaped] of [
      ['~~~ nuốt phần sau', '\\~\\~\\~ nuốt'],
      ['--- kẻ ngang', '\\--- kẻ'],
      ['- gạch đầu dòng', '\\- gạch'],
      ['+ cộng', '\\+ cộng'],
      ['=== gạch dưới', '\\=== gạch'],
      ['1. đánh số', '1\\. đánh'],
      ['2) đánh số', '2\\) đánh'],
    ]) {
      expect(made(`  ${start}`)).toContain(`\n\n${escaped}`)
    }
  })

  it('tên file bỏ đuôi pdf và ký tự không hợp lệ', () => {
    expect(fileName('a/b: "c".PDF')).toBe('a_b_ _c_ - tom-tat.md')
  })

  it('in: dựng trang in bằng chữ thuần rồi dọn sau khi in', () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => {})
    printSummary(sheet)
    printSummary(sheet)
    const pages = document.querySelectorAll('body > .print-sheet')
    expect(pages).toHaveLength(1)
    expect(pages[0].querySelector('h1')!.textContent).toBe('Giáo trình.pdf')
    expect(pages[0].querySelector('b')).toBeNull()
    expect(pages[0].textContent).toContain('Đáp án: Duy nhất')
    expect(print).toHaveBeenCalledTimes(2)
    window.dispatchEvent(new Event('afterprint'))
    expect(document.querySelector('.print-sheet')).toBeNull()
  })
})
