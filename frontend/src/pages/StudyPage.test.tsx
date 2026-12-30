import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'
import { AiTabs } from '../documents/AiTabs'
import { ToastProvider } from '../components/ToastProvider'
import { toAnki, type Card } from '../study/types'

type Call = { key: string; body?: Record<string, unknown>; params?: unknown }
let calls: Call[]
let replies: Record<string, unknown | (() => unknown)>
let failures: Record<string, { status: number; body: object }>

const today = new Date(Date.now() + 7 * 3600_000).toISOString().slice(0, 10)
const card = (id: number, over: Partial<Card> = {}): Card => ({
  id,
  documentId: 5,
  documentTitle: 'Hợp đồng',
  question: `Câu ${id}?`,
  answer: `Đáp ${id}`,
  page: 2,
  dueOn: today,
  reviews: 0,
  next: { AGAIN: 0, HARD: 1, GOOD: 2, EASY: 4 },
  ...over,
})

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({
    key,
    body: typeof config.data === 'string' ? JSON.parse(config.data) : undefined,
    params: config.params,
  })
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  const failure = failures[key]
  if (failure) throw new AxiosError('lỗi', undefined, config, null, reply(failure.body, failure.status))
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  const value = replies[key]
  return reply((typeof value === 'function' ? await value() : value) ?? {})
}

beforeEach(() => {
  calls = []
  failures = { 'GET /documents/5/summary': { status: 404, body: { code: 'SUMMARY_NOT_FOUND' } } }
  replies = { 'GET /documents/5/summaries': [] }
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = (url: string) =>
  render(
    <MemoryRouter initialEntries={[url]}>
      <App />
    </MemoryRouter>,
  )
const press = (name: string | RegExp) => fireEvent.click(screen.getByRole('button', { name }))
const made = (key: string) => calls.filter((c) => c.key === key)

describe('trang Ôn tập', () => {
  it('chưa có thẻ thì chỉ cách tạo', async () => {
    replies['GET /study'] = { due: 0, reviewedToday: 0, streak: 0, upcoming: [], decks: [] }
    open('/study')
    expect(await screen.findByText('Chưa có thẻ ôn tập nào.')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Chọn tài liệu' }).getAttribute('href')).toBe('/documents')
  })

  it('hiện số thẻ đến hạn, chuỗi ngày và từng tài liệu', async () => {
    replies['GET /study'] = {
      due: 3,
      reviewedToday: 7,
      streak: 4,
      upcoming: [{ date: '2026-12-30', count: 3 }],
      decks: [
        { documentId: 5, title: 'Hợp đồng', total: 9, due: 3 },
        { documentId: 6, title: 'Giáo trình', total: 2, due: 0 },
      ],
    }
    open('/study')
    expect(await screen.findByRole('heading', { name: '3 thẻ cần ôn hôm nay' })).toBeTruthy()
    expect(screen.getByText('4 ngày liên tiếp')).toBeTruthy()
    expect(screen.getByText(/^Th.* 4$/)).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Bắt đầu ôn' }).getAttribute('href')).toBe('/study?review=all')
    expect(screen.getByRole('link', { name: 'Ôn 3 thẻ' }).getAttribute('href')).toBe('/study?review=5')
    expect(within(screen.getByText('Giáo trình').closest('li')!).getByText('Đã ôn xong')).toBeTruthy()
  })
})

describe('buổi ôn', () => {
  it('lật thẻ, chấm bằng phím; thẻ quên được hỏi lại với số lần chấm mới; hết thì hỏi máy chủ còn không', async () => {
    const batches = [[card(1), card(2)], []]
    replies['GET /study/queue'] = () => batches.shift()
    replies['POST /cards/1/review'] = () => card(1, { reviews: made('POST /cards/1/review').length })
    open('/study?review=5')

    expect(await screen.findByRole('heading', { name: 'Câu 1?' })).toBeTruthy()
    expect(calls.find((c) => c.key === 'GET /study/queue')!.params).toEqual({ documentId: '5' })
    expect(screen.queryByText('Đáp 1')).toBeNull()
    fireEvent.keyDown(document.body, { key: '3' }) // chưa lật thì chưa chấm được
    // bộ nghe phím gắn sau khi vẽ xong, máy chậm thì phím đầu có thể đến sớm hơn
    await waitFor(() => {
      fireEvent.keyDown(document.body, { key: ' ' })
      expect(screen.getByText('Đáp 1')).toBeTruthy()
    })
    expect(document.activeElement?.textContent).toContain('Đáp 1')
    expect(screen.getByRole('link', { name: 'Xem trang 2 trong tài liệu' }).getAttribute('href')).toBe(
      '/documents/5?page=2',
    )
    expect(screen.getByRole('button', { name: /Nhớ sau 2 ngày/ })).toBeTruthy()

    press(/Quên/)
    expect(await screen.findByRole('heading', { name: 'Câu 2?' })).toBeTruthy()
    press('Hiện đáp án')
    fireEvent.keyDown(document.body, { key: '4' })
    expect(await screen.findByRole('heading', { name: 'Câu 1?' })).toBeTruthy()
    press('Hiện đáp án')
    press(/Nhớ/)

    expect(await screen.findByText('Hết thẻ cần ôn hôm nay')).toBeTruthy()
    expect(screen.getByText('Bạn vừa ôn 3 lượt.')).toBeTruthy()
    expect(calls.filter((c) => c.key.endsWith('/review')).map((c) => [c.key, c.body])).toEqual([
      ['POST /cards/1/review', { grade: 'AGAIN', reviews: 0 }],
      ['POST /cards/2/review', { grade: 'EASY', reviews: 0 }],
      ['POST /cards/1/review', { grade: 'GOOD', reviews: 1 }],
    ])
  })

  it('lỗi khi chấm thì giữ nguyên thẻ và đáp án', async () => {
    replies['GET /study/queue'] = [card(1)]
    failures['POST /cards/1/review'] = { status: 500, body: { message: 'Hệ thống gặp lỗi. Vui lòng thử lại sau.' } }
    open('/study?review=all')
    await screen.findByRole('heading', { name: 'Câu 1?' })
    press('Hiện đáp án')
    press(/Nhớ/)
    expect(await screen.findByText('Hệ thống gặp lỗi. Vui lòng thử lại sau.')).toBeTruthy()
    expect(screen.getByText('Đáp 1')).toBeTruthy()
    await waitFor(() => expect(screen.getByRole('button', { name: /Nhớ/ }).hasAttribute('disabled')).toBe(false))
  })

  it('thẻ đã bị xóa ở tab khác thì bỏ qua, không kẹt lại', async () => {
    replies['GET /study/queue'] = [card(1), card(2)]
    failures['POST /cards/1/review'] = { status: 404, body: { code: 'NOT_FOUND', message: 'x' } }
    open('/study?review=all')
    await screen.findByRole('heading', { name: 'Câu 1?' })
    press('Hiện đáp án')
    press(/Nhớ/)
    expect(await screen.findByRole('heading', { name: 'Câu 2?' })).toBeTruthy()
    expect(screen.getByText('Thẻ này đã bị xóa nên được bỏ qua.')).toBeTruthy()
    expect(screen.queryByText('Đáp 2')).toBeNull()
  })

  it('chấm Quên thẻ mà tab khác đã chấm xong thì không hỏi lại; hết lô thì focus vào thẻ mới', async () => {
    const batches = [[card(1)], [card(3)], []]
    replies['GET /study/queue'] = () => batches.shift()
    replies['POST /cards/1/review'] = card(1, { reviews: 1, dueOn: '2099-01-01' })
    open('/study?review=all')
    await screen.findByRole('heading', { name: 'Câu 1?' })
    press('Hiện đáp án')
    press(/Quên/)
    const next = await screen.findByRole('heading', { name: 'Câu 3?' })
    await waitFor(() => expect(document.activeElement).toBe(next))
    replies['POST /cards/3/review'] = card(3, { reviews: 1 })
    press('Hiện đáp án')
    press(/Nhớ/)
    const finished = await screen.findByRole('heading', { name: 'Hết thẻ cần ôn hôm nay' })
    await waitFor(() => expect(document.activeElement).toBe(finished))
  })

  it('tham số review lạ thì về trang tổng quan', async () => {
    replies['GET /study'] = { due: 0, reviewedToday: 0, streak: 0, upcoming: [], decks: [] }
    open('/study?review=../5')
    expect(await screen.findByText('Chưa có thẻ ôn tập nào.')).toBeTruthy()
  })
})

describe('thẻ trong trang tài liệu', () => {
  const panel = async () => {
    render(
      <MemoryRouter initialEntries={['/documents/5?tab=cards']}>
        <ToastProvider>
          <AiTabs documentId={5} title="Hợp đồng" onPage={onPage} />
        </ToastProvider>
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: 'Tạo thẻ bằng AI' })
  }
  const onPage = vi.fn()
  const dialog = () => within(screen.getByRole('dialog'))

  it('tạo bằng AI theo khoảng trang, xong thì tải lại và báo số thẻ', async () => {
    replies['GET /documents/5/cards'] = () => (made('GET /documents/5/cards').length > 1 ? [card(1)] : [])
    replies['POST /documents/5/cards/generate'] = { added: 1, skipped: 2 }
    await panel()
    press('Tạo thẻ bằng AI')
    fireEvent.change(dialog().getByLabelText('Từ trang'), { target: { value: '3' } })
    fireEvent.click(dialog().getByRole('button', { name: 'Tạo thẻ' }))
    expect(dialog().getByRole('alert').textContent).toContain('Nhập cả hai ô')
    fireEvent.change(dialog().getByLabelText('Đến trang'), { target: { value: '4' } })
    await waitFor(() => expect(dialog().getByRole('button', { name: 'Tạo thẻ' }).hasAttribute('disabled')).toBe(false))
    fireEvent.click(dialog().getByRole('button', { name: 'Tạo thẻ' }))

    expect(await screen.findByText('Đã thêm 1 thẻ ôn tập, bỏ qua 2 câu vì trùng hoặc đã đủ 300 thẻ.')).toBeTruthy()
    expect(await screen.findByText('Câu 1?')).toBeTruthy()
    expect(made('POST /documents/5/cards/generate').map((c) => c.body)).toEqual([{ pageFrom: 3, pageTo: 4 }])
    expect(screen.getByRole('link', { name: 'Ôn 1 thẻ' }).getAttribute('href')).toBe('/study?review=5')
    press('Trang 2')
    expect(onPage).toHaveBeenCalledWith(2)
  })

  it('hết lượt AI thì báo, thẻ cũ còn nguyên', async () => {
    replies['GET /documents/5/cards'] = [card(1, { dueOn: '2099-01-02' })]
    failures['POST /documents/5/cards/generate'] = {
      status: 429,
      body: {
        message: 'Bạn đã dùng hết lượt AI hôm nay cho chức năng này. Lượt mới có từ 00:00 (giờ Việt Nam).',
      },
    }
    await panel()
    press('Tạo thẻ bằng AI')
    fireEvent.click(dialog().getByRole('button', { name: 'Tạo thẻ' }))
    expect(await screen.findByText(/Bạn đã dùng hết lượt AI hôm nay/)).toBeTruthy()
    expect(screen.getByText('Câu 1?')).toBeTruthy()
    expect(screen.getByText(/Ôn lại 2\/1\/2099/)).toBeTruthy()
    expect(screen.queryByRole('link', { name: /Ôn \d+ thẻ/ })).toBeNull()
    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Tạo thẻ bằng AI' }).hasAttribute('disabled')).toBe(false),
    )
  })

  it('lưu về muộn không đóng hộp thoại mở sau', async () => {
    replies['GET /documents/5/cards'] = [card(1), card(2)]
    let finish = () => {}
    replies['PUT /cards/1'] = () => new Promise((resolve) => (finish = () => resolve({})))
    await panel()
    press('Sửa thẻ: Câu 1?')
    fireEvent.click(dialog().getByRole('button', { name: 'Lưu' }))
    await waitFor(() => expect(made('PUT /cards/1')).toHaveLength(1))
    fireEvent.click(dialog().getByRole('button', { name: 'Hủy' }))
    press('Sửa thẻ: Câu 2?')
    fireEvent.change(dialog().getByLabelText('Đáp án'), { target: { value: 'đang gõ' } })
    finish()
    expect(await screen.findByText('Đã lưu thẻ.')).toBeTruthy()
    expect(dialog().getByLabelText<HTMLTextAreaElement>('Đáp án').value).toBe('đang gõ')
  })

  it('sang mục khác trong lúc tạo thẻ thì vẫn được báo lỗi', async () => {
    replies['GET /documents/5/cards'] = []
    let fail = () => {}
    replies['POST /documents/5/cards/generate'] = () =>
      new Promise((_, reject) => (fail = () => reject(new Error('mất mạng'))))
    await panel()
    press('Tạo thẻ bằng AI')
    fireEvent.click(dialog().getByRole('button', { name: 'Tạo thẻ' }))
    await waitFor(() => expect(made('POST /documents/5/cards/generate')).toHaveLength(1))
    fireEvent.click(screen.getByRole('tab', { name: 'Tóm tắt' }))
    fail()
    await waitFor(() => expect(document.querySelector('.notice-error')).toBeTruthy())
  })

  it('sửa và xóa thẻ', async () => {
    replies['GET /documents/5/cards'] = [card(1)]
    await panel()
    press('Sửa thẻ: Câu 1?')
    fireEvent.change(dialog().getByLabelText('Đáp án'), { target: { value: 'Mới' } })
    fireEvent.change(dialog().getByLabelText(/Trang nguồn/), { target: { value: '' } })
    fireEvent.click(dialog().getByRole('button', { name: 'Lưu' }))
    expect(await screen.findByText('Đã lưu thẻ.')).toBeTruthy()
    expect(made('PUT /cards/1')[0].body).toEqual({ question: 'Câu 1?', answer: 'Mới', page: null })
    expect(screen.queryByRole('dialog')).toBeNull()

    press('Xóa thẻ: Câu 1?')
    fireEvent.click(dialog().getByRole('button', { name: 'Xóa thẻ' }))
    expect(await screen.findByText('Đã xóa thẻ.')).toBeTruthy()
    expect(made('DELETE /cards/1')).toHaveLength(1)
  })
})

it('file Anki giữ được ngoặc kép, xuống dòng, tab và không có khoảng trắng trong tag', () => {
  const text = toAnki([card(1, { question: 'Thế nào là "A"?', answer: 'x\ty\nz', documentTitle: 'Hợp đồng thuê' })])
  expect(text.split('\n').slice(0, 3)).toEqual(['#separator:tab', '#html:false', '#tags column:3'])
  expect(text).toContain('"Thế nào là ""A""?"\t"x\ty\nz\n(trang 2)"\t"Hợp_đồng_thuê"\n')
})
