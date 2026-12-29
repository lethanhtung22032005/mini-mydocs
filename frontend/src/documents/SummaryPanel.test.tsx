import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { SummaryPanel } from './SummaryPanel'

type Outcome = { status: number; data: unknown }
let replies: Record<string, Outcome[]>
let calls: string[]
let hold: Promise<void> | undefined
let saved: { style: string; pageFrom: number; pageTo: number; createdAt: string }[]
let asked: { method: string; values: unknown }[]

const summary = (overview: string) => ({
  language: 'vi',
  overview,
  keyPoints: [{ point: 'Khóa chính là duy nhất', pages: [1, 4] }],
  keywords: ['khóa chính', 'giao dịch'],
  createdAt: '2026-12-16T10:00:00Z',
})
const fail = (status: number, code: string, message: string) => ({ status, data: { code, message } })
const none = fail(404, 'SUMMARY_NOT_FOUND', 'Tài liệu này chưa có bản tóm tắt.')

const adapter: AxiosAdapter = async (config) => {
  const key = config.method!.toUpperCase()
  const done = (data: unknown) => ({ status: 200, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (config.url!.endsWith('/summaries')) return done(saved)
  asked.push({ method: key, values: key === 'GET' ? config.params : JSON.parse(config.data) })
  calls.push(`${key} ${config.url}`)
  if (key === 'POST') await hold
  const queue = replies[key]
  const next = queue.length > 1 ? queue.shift()! : queue[0]
  const response = { ...next, config, headers: {}, statusText: '' } as AxiosResponse
  if (next.status >= 400) throw new AxiosError('lỗi', undefined, config, null, response)
  return response
}

beforeEach(() => {
  calls = []
  hold = undefined
  saved = []
  asked = []
  replies = { GET: [none], POST: [{ status: 200, data: summary('Bản mới') }] }
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const onPage = vi.fn()
const open = () => render(<SummaryPanel documentId={3} title="Giáo trình.pdf" onPage={onPage} />)
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))

describe('Tóm tắt AI', () => {
  it('chưa có thì mời tạo, không tự gọi AI', async () => {
    open()
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    expect(calls).toEqual(['GET /documents/3/summary'])
    expect(asked[0].values).toEqual({ style: 'KEY_POINTS' })
    press('Tạo tóm tắt')
    expect(screen.getByRole('status').textContent).toContain('Đang tóm tắt')
    await screen.findByText('Bản mới')
    expect(calls).toEqual(['GET /documents/3/summary', 'POST /documents/3/summary'])
  })

  it('hiện tổng quan, ý chính, từ khóa và nhảy đúng trang', async () => {
    replies.GET = [{ status: 200, data: summary('Bản cũ') }]
    open()
    await screen.findByText('Bản cũ')
    expect(screen.getByText('Khóa chính là duy nhất')).toBeTruthy()
    expect(screen.getByText('giao dịch')).toBeTruthy()
    press('Trang 4')
    expect(onPage).toHaveBeenCalledWith(4)
    press('Tạo lại')
    await screen.findByText('Bản mới')
    expect(screen.queryByText('Bản cũ')).toBeNull()
  })

  it('tạo lại bị lỗi thì giữ bản cũ và báo lý do', async () => {
    replies.GET = [{ status: 200, data: summary('Bản cũ') }]
    replies.POST = [fail(503, 'AI_UNAVAILABLE', 'AI đang bận, vui lòng thử lại sau.')]
    open()
    await screen.findByText('Bản cũ')
    press('Tạo lại')
    await screen.findByText('AI đang bận, vui lòng thử lại sau.')
    expect(screen.getByText('Bản cũ')).toBeTruthy()
    expect((screen.getByRole('button', { name: 'Tạo lại' }) as HTMLButtonElement).disabled).toBe(false)
  })

  it('tải bản tóm tắt bị lỗi thì thử lại được', async () => {
    replies.GET = [fail(500, 'INTERNAL_ERROR', 'Lỗi máy chủ'), { status: 200, data: summary('Bản cũ') }]
    open()
    await screen.findByText('Lỗi máy chủ')
    press('Thử lại')
    await screen.findByText('Bản cũ')
  })

  it('rời đi rồi quay lại khi đang tóm tắt thì không gọi AI lần nữa', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    const first = open()
    fireEvent.click(await screen.findByRole('button', { name: 'Tạo tóm tắt' }))
    first.unmount()
    open()
    const button = await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    expect((button as HTMLButtonElement).disabled).toBe(true)
    expect(screen.getByRole('status').textContent).toContain('Đang tóm tắt')
    release()
    await screen.findByText('Bản mới')
    expect(calls.filter((c) => c.startsWith('POST'))).toHaveLength(1)
  })

  const choose = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

  it('tạo theo kiểu và khoảng trang đã chọn, câu hỏi ôn tập giấu đáp án', async () => {
    replies.POST = [
      {
        status: 200,
        data: {
          ...summary('Ôn chương 1'),
          keyPoints: [{ point: 'Khóa chính là gì?', pages: [2], answer: 'Duy nhất' }],
        },
      },
    ]
    open()
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    choose('Kiểu tóm tắt', 'QUIZ')
    choose('Từ trang', '2')
    choose('Đến trang', '5')
    fireEvent.click(await screen.findByRole('button', { name: 'Tạo tóm tắt' }))
    await screen.findByText('Ôn chương 1')
    expect(asked.at(-1)).toEqual({ method: 'POST', values: { style: 'QUIZ', pageFrom: 2, pageTo: 5 } })
    expect(screen.getByRole('heading', { name: 'Câu hỏi' })).toBeTruthy()
    expect(screen.getByText('Đáp án').closest('details')!.open).toBe(false)
    expect(screen.getByText('Duy nhất')).toBeTruthy()
  })

  it('khoảng trang nhập dở hoặc ngược thì chưa đọc và chưa tạo được', async () => {
    open()
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    const before = asked.length
    choose('Từ trang', '5')
    expect(screen.queryByRole('button', { name: 'Tạo tóm tắt' })).toBeNull()
    choose('Đến trang', '2')
    expect(screen.queryByRole('button', { name: 'Tạo tóm tắt' })).toBeNull()
    expect(screen.getByText(/Nhập cả hai ô/)).toBeTruthy()
    expect(asked).toHaveLength(before)
  })

  it('số trang lẻ thì chưa đọc và chưa tạo được', async () => {
    open()
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    fireEvent.change(screen.getByLabelText('Từ trang'), { target: { value: '1.5' } })
    fireEvent.change(screen.getByLabelText('Đến trang'), { target: { value: '3' } })
    expect(screen.getByText(/số nguyên/)).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Tạo tóm tắt' })).toBeNull()
    expect(calls).toHaveLength(1)
  })

  it('chọn khoảng trang chưa có bản thì nói rõ là khoảng đang chọn', async () => {
    open()
    await screen.findByText('Chưa có bản tóm tắt cho tài liệu này.')
    fireEvent.change(screen.getByLabelText('Từ trang'), { target: { value: '2' } })
    fireEvent.change(screen.getByLabelText('Đến trang'), { target: { value: '3' } })
    await screen.findByText('Chưa có bản tóm tắt cho kiểu và khoảng trang đang chọn.')
  })

  it('mở lại bản đã lưu từ danh sách', async () => {
    saved = [{ style: 'BRIEF', pageFrom: 3, pageTo: 4, createdAt: '2026-12-17T01:00:00Z' }]
    open()
    fireEvent.click(await screen.findByRole('button', { name: 'Ngắn · trang 3–4' }))
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    expect(asked.at(-1)).toEqual({ method: 'GET', values: { style: 'BRIEF', from: 3, to: 4 } })
    expect((screen.getByLabelText('Từ trang') as HTMLInputElement).value).toBe('3')
  })

  it('xuất bản đang xem ra PDF kèm tên tài liệu', async () => {
    replies.GET = [{ status: 200, data: summary('Bản cũ') }]
    const print = vi.spyOn(window, 'print').mockImplementation(() => {})
    open()
    fireEvent.click(await screen.findByRole('button', { name: 'Xuất PDF' }))
    expect(document.querySelector('.print-sheet h1')!.textContent).toBe('Giáo trình.pdf')
    expect(screen.getByRole('button', { name: 'Tải Markdown' })).toBeTruthy()
    expect(print).toHaveBeenCalledOnce()
    window.dispatchEvent(new Event('afterprint'))
    print.mockRestore()
  })

  it('rời trang thì bỏ trang in dù trình duyệt không báo in xong', async () => {
    replies.GET = [{ status: 200, data: summary('Bản cũ') }]
    const print = vi.spyOn(window, 'print').mockImplementation(() => {})
    const view = open()
    fireEvent.click(await screen.findByRole('button', { name: 'Xuất PDF' }))
    view.unmount()
    expect(document.querySelector('.print-sheet')).toBeNull()
    print.mockRestore()
  })
})
