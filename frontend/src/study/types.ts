import { translate } from '../i18n/i18n'

export type Grade = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'

export type Card = {
  id: number
  documentId: number
  documentTitle: string
  question: string
  answer: string
  page: number | null
  /** YYYY-MM-DD, giờ Việt Nam */
  dueOn: string
  reviews: number
  next: Record<Grade, number>
}

/** Hôm nay theo giờ Việt Nam, cùng cách tính ngày với máy chủ. */
export const today = () => new Date(Date.now() + 7 * 3600_000).toISOString().slice(0, 10)

export type Added = { added: number; skipped: number }

export const addedMessage = ({ added, skipped }: Added) =>
  added === 0
    ? translate('Không có câu nào mới, các câu này đã có thẻ.')
    : skipped === 0
      ? translate('Đã thêm {n} thẻ ôn tập.', { n: added })
      : translate('Đã thêm {n} thẻ ôn tập, bỏ qua {skipped} câu vì trùng hoặc đã đủ 300 thẻ.', { n: added, skipped })

/** Lưu dữ liệu do trình duyệt tạo thành một file tải về. */
export function saveText(text: string, name: string) {
  const url = URL.createObjectURL(new Blob([text], { type: 'text/plain;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  URL.revokeObjectURL(url)
}

const quoted = (text: string) => `"${text.replaceAll('"', '""')}"`

/** File văn bản Anki nhập được thẳng: mỗi dòng một thẻ, cột cách nhau bằng tab. */
export const toAnki = (cards: Card[]) =>
  ['#separator:tab', '#html:false', '#tags column:3']
    .concat(
      cards.map((c) => {
        const answer = c.page ? `${c.answer}\n(${translate('trang {pages}', { pages: c.page })})` : c.answer
        // tag của Anki không được chứa khoảng trắng
        return [c.question, answer, c.documentTitle.replace(/\s+/g, '_')].map(quoted).join('\t')
      }),
    )
    .join('\n') + '\n'
