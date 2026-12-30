import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import ts from 'typescript'
import { afterEach, describe, expect, it } from 'vitest'
import errorCodes from '../../../backend/src/main/java/com/minimydocs/common/ErrorCode.java?raw'
import processingErrors from '../../../backend/src/main/java/com/minimydocs/processing/ProcessingError.java?raw'
import chatDtos from '../../../backend/src/main/java/com/minimydocs/chat/ChatDtos.java?raw'
import summaryService from '../../../backend/src/main/java/com/minimydocs/ai/SummaryService.java?raw'
import studyService from '../../../backend/src/main/java/com/minimydocs/study/StudyService.java?raw'
import authService from '../../../backend/src/main/java/com/minimydocs/auth/AuthService.java?raw'
import profileService from '../../../backend/src/main/java/com/minimydocs/auth/ProfileService.java?raw'
import validation from '../../../backend/src/main/resources/ValidationMessages.properties?raw'
import { detect, msg, setLang, translate, useT } from './i18n'
import { LanguageSwitch } from './LanguageSwitch'
import { MESSAGES } from './messages'
import { serverText } from './serverText'

const VIETNAMESE = /[ăâđêôơưĂÂĐÊÔƠƯ\u1ea0-\u1ef9àáãèéìíĩòóõùúũýÀÁÃÈÉÌÍĨÒÓÕÙÚŨÝ]/

afterEach(() => {
  cleanup()
  setLang('vi')
})

function Sample() {
  const t = useT()
  return <p>{t('Đăng xuất')}</p>
}

it('đổi ngôn ngữ thì chữ đổi ngay, trang khai đúng lang và lựa chọn được nhớ', () => {
  render(
    <>
      <LanguageSwitch />
      <Sample />
    </>,
  )
  expect(screen.getByText('Đăng xuất')).toBeTruthy()
  fireEvent.change(screen.getByRole('combobox', { name: 'Ngôn ngữ' }), { target: { value: 'ja' } })
  expect(screen.getByText('ログアウト')).toBeTruthy()
  expect(document.documentElement.lang).toBe('ja')
  expect(localStorage.getItem('mini-mydocs-lang')).toBe('ja')
  // tên ngôn ngữ luôn viết bằng chính ngôn ngữ đó để người đọc tìm lại được
  expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['Tiếng Việt', 'English', '日本語'])
})

it('đổi ở tab khác thì tab này đổi theo', () => {
  render(<Sample />)
  fireEvent(window, new StorageEvent('storage', { key: 'mini-mydocs-lang', newValue: 'en' }))
  expect(screen.getByText('Log out')).toBeTruthy()
})

it('lần đầu theo ngôn ngữ trình duyệt, đã chọn thì theo lựa chọn, không khớp thì tiếng Việt', () => {
  expect(detect(null, ['ja-JP', 'en'])).toBe('ja')
  expect(detect(null, ['fr-FR', 'en-US'])).toBe('en')
  expect(detect(null, ['fr'])).toBe('vi')
  expect(detect('en', ['ja'])).toBe('en')
  expect(detect('lạ', ['ja'])).toBe('ja')
})

it('chèn giá trị vào câu và chia số ít, số nhiều trong tiếng Anh', () => {
  expect(translate('{n} tài liệu', { n: 3 })).toBe('3 tài liệu')
  setLang('en')
  expect(translate('{n} tài liệu', { n: 1 })).toBe('1 document')
  expect(translate('{n} tài liệu', { n: 3 })).toBe('3 documents')
  expect(translate(msg('Đăng xuất'))).toBe('Log out')
})

describe('bảng dịch', () => {
  const names = (text: string) => [...new Set(Array.from(text.matchAll(/\{(\w+)/g), (m) => m[1]))].sort()
  it.each(Object.entries(MESSAGES))('"%s" có đủ bản Anh, Nhật', (key, translations) => {
    expect(translations).toHaveLength(2)
    for (const text of translations) {
      expect(text.trim()).not.toBe('')
      expect(VIETNAMESE.test(text), text).toBe(false)
      expect(names(text)).toEqual(names(key))
    }
  })
})

describe('thông báo từ máy chủ', () => {
  const messages = (source: string) =>
    Array.from(source.matchAll(/^ {4}[A-Z_]+\((?:HttpStatus\.\w+,\s*)?"([^"]+)"\)[,;]/gm), (m) => m[1])

  it('mọi mã lỗi và lỗi xử lý tài liệu đều có bản dịch', () => {
    const all = [...messages(errorCodes), ...messages(processingErrors)]
    expect(all.length).toBe(
      Array.from((errorCodes + processingErrors).matchAll(/^ {4}[A-Z_]+\((HttpStatus|")/gm)).length,
    )
    expect(all.filter((message) => !Object.hasOwn(MESSAGES, message))).toEqual([])
  })

  it.each([
    [chatDtos, 'Danh mục đã xóa'],
    [chatDtos, 'Danh mục: '],
    [chatDtos, 'Toàn bộ thư viện'],
    [summaryService, 'Các trang này không có chữ để tóm tắt'],
    [summaryService, 'Khoảng trang phải nằm trong 1–'],
    [studyService, 'Số trang phải nằm trong 1–'],
    [authService, 'Mật khẩu quá dài, tối đa 72 byte'],
    [profileService, 'Mật khẩu quá dài, tối đa 72 byte'],
    [profileService, 'Mật khẩu hiện tại không đúng'],
    [validation, 'Mật khẩu phải có cả chữ và số'],
  ])('câu riêng lẻ khớp từng chữ với máy chủ (%#)', (source, message) => {
    expect(source.includes(`"${message}"`) || source.includes(`=${message}`)).toBe(true)
    expect(Object.keys(MESSAGES).some((key) => key === message || key.startsWith(`${message}{`))).toBe(true)
  })

  it('câu có số thì dịch cả câu; câu lạ thì giữ nguyên', () => {
    setLang('en')
    expect(serverText('Khoảng trang phải nằm trong 1–12')).toBe('The page range must be within 1–12')
    expect(serverText('Danh mục: Học tập')).toBe('Category: Học tập')
    expect(serverText('Câu chưa ai dịch')).toBe('Câu chưa ai dịch')
  })
})

/** Câu nằm trong t(), msg(), translate(), kể cả t(điều kiện ? 'a' : 'b'); thông báo của `new Error` không hiện ra màn hình. */
function wrapped(node: ts.Node) {
  let parent = node.parent
  while (ts.isConditionalExpression(parent) || ts.isParenthesizedExpression(parent)) parent = parent.parent
  if (ts.isNewExpression(parent)) return true
  return ts.isCallExpression(parent) && ['t', 'msg', 'translate'].includes(parent.expression.getText())
}

function untranslated(node: ts.Node) {
  if (ts.isJsxText(node)) return /\p{L}{2}/u.test(node.text) && node.text.trim() !== 'Mini MyDocs'
  // câu không dấu ('Trang sau') và chữ viết tắt ('tr.') thì nhận ra theo chỗ dùng
  if (ts.isTemplateHead(node) || ts.isTemplateMiddleOrTemplateTail(node)) {
    return VIETNAMESE.test(node.text) || /\b(tr\.|trang )/.test(node.text)
  }
  if (!ts.isStringLiteral(node) && !ts.isNoSubstitutionTemplateLiteral(node)) return false
  const label =
    ts.isJsxAttribute(node.parent) && /^(aria-label|title|placeholder|alt|label|hint)$/.test(node.parent.name.getText())
  const words = VIETNAMESE.test(node.text) || (label ? /\p{L}{2}/u.test(node.text) : Object.hasOwn(MESSAGES, node.text))
  return words && !wrapped(node)
}

it('mọi câu chữ trong giao diện đều đi qua bảng dịch', () => {
  const sources = import.meta.glob<string>(['../**/*.{ts,tsx}', '!../**/*.test.*', '!./*'], {
    query: '?raw',
    import: 'default',
    eager: true,
  })
  const wrong: string[] = []
  for (const [file, code] of Object.entries(sources)) {
    const tree = ts.createSourceFile(file, code, ts.ScriptTarget.Latest, true)
    const visit = (node: ts.Node) => {
      if (untranslated(node)) {
        wrong.push(`${file}:${tree.getLineAndCharacterOfPosition(node.getStart()).line + 1} ${node.getText()}`)
      }
      ts.forEachChild(node, visit)
    }
    visit(tree)
  }
  expect(wrong).toEqual([])
})
