import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { ChatPanel } from './ChatPanel'

let posts: { url: string; question: string }[]
let history: unknown[]
let failure: { data: unknown } | undefined
let hold: Promise<void> | undefined
let answer: Record<string, unknown>

const message = (messageId: number, role: string, text: string, extra = {}) => ({
  messageId,
  role,
  answer: text,
  notFound: false,
  citations: [],
  createdAt: '2026-12-16T10:00:00Z',
  ...extra,
})
const cited = message(2, 'ASSISTANT', 'Thời hạn là **12 tháng** [1].', {
  citations: [
    { sourceNo: 1, documentId: 3, documentTitle: 'Hợp đồng', page: 2, excerpt: 'Thời hạn thuê 12 tháng', score: 0.8 },
  ],
})

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  return reply({ sessionId: 9, messages: history })
}

let partial = ''
const event = (name: string, data: unknown) => `event:${name}\ndata:${JSON.stringify(data)}\n\n`

/** Máy chủ giả của dòng trả lời: gửi `partial` trước, chờ `hold`, rồi gửi done hoặc error. */
const streaming = async (url: string, init: RequestInit) => {
  posts.push({ url, question: JSON.parse(init.body as string).question })
  const encoder = new TextEncoder()
  return new Response(
    new ReadableStream({
      async start(c) {
        init.signal!.addEventListener('abort', () => c.error(new DOMException('dừng', 'AbortError')))
        if (partial) c.enqueue(encoder.encode(event('delta', { text: partial })))
        await hold
        if (init.signal!.aborted) return
        c.enqueue(encoder.encode(failure ? event('error', failure.data) : event('done', answer)))
        c.close()
      },
    }),
  )
}

beforeEach(() => {
  posts = []
  history = []
  failure = undefined
  hold = undefined
  answer = cited
  partial = ''
  vi.stubGlobal('fetch', streaming)
  api.defaults.adapter = adapter
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

const onPage = vi.fn()
const open = (props: { onPage?: (page: number) => void } = { onPage }) =>
  render(
    <MemoryRouter>
      <ChatPanel documentId={3} {...props} />
    </MemoryRouter>,
  )
const box = () => screen.getByLabelText('Câu hỏi') as HTMLTextAreaElement
const type = (value: string) => fireEvent.change(box(), { target: { value } })
const send = () => fireEvent.click(screen.getByRole('button', { name: 'Gửi' }))
const ready = () => waitFor(() => expect(screen.getByLabelText('Câu hỏi')).toBeTruthy())

describe('Hỏi đáp AI', () => {
  it('hiện lịch sử, nguồn có đoạn trích; bấm nguồn thì nhảy trang', async () => {
    history = [message(1, 'USER', 'Thời hạn bao lâu?'), cited]
    open()
    await screen.findByText('Thời hạn bao lâu?')
    expect(screen.getByText('12 tháng').tagName).toBe('STRONG')
    expect(screen.getByText('Thời hạn thuê 12 tháng')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: '[1] Hợp đồng – trang 2' }))
    expect(onPage).toHaveBeenCalledWith(2)
  })

  it('ngoài trang tài liệu thì nguồn là liên kết tới đúng trang', async () => {
    history = [cited]
    open({})
    const link = await screen.findByRole('link', { name: '[1] Hợp đồng – trang 2' })
    expect(link.getAttribute('href')).toBe('/documents/3?page=2')
  })

  it('gửi bằng nút hoặc Enter, hiện câu hỏi ngay trong lúc chờ', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    open()
    await ready()
    type('  Thời hạn?  ')
    fireEvent.keyDown(box(), { key: 'Enter' })
    expect(screen.getByRole('status').textContent).toContain('Đang trả lời')
    expect(screen.getByText('Thời hạn?')).toBeTruthy()
    expect(box().value).toBe('')
    release()
    await screen.findByText('12 tháng')
    expect(posts).toEqual([{ url: '/api/chat/sessions/9/messages/stream', question: 'Thời hạn?' }])
  })

  it('câu rỗng hoặc quá 1000 ký tự thì không gửi được', async () => {
    open()
    await ready()
    const button = () => screen.getByRole('button', { name: 'Gửi' }) as HTMLButtonElement
    type('   ')
    expect(button().disabled).toBe(true)
    type('a'.repeat(1001))
    expect(button().disabled).toBe(true)
    expect(screen.getByText('1001/1000 ký tự, hãy rút ngắn câu hỏi.')).toBeTruthy()
    fireEvent.keyDown(box(), { key: 'Enter' })
    expect(posts).toHaveLength(0)
  })

  it('lỗi AI thì giữ câu hỏi và gửi lại được', async () => {
    failure = { data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
    open()
    await ready()
    type('Thời hạn?')
    send()
    await screen.findByText('AI đang bận, vui lòng thử lại sau.')
    expect(box().value).toBe('Thời hạn?')
    failure = undefined
    fireEvent.click(screen.getByRole('button', { name: 'Gửi lại' }))
    await screen.findByText('12 tháng')
    expect(posts).toHaveLength(2)
  })

  it('rời đi rồi quay lại khi đang chờ thì không gửi trùng được', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    const first = open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    first.unmount()
    open()
    await screen.findByText('Thời hạn?')
    type('câu khác')
    expect(screen.queryByRole('button', { name: 'Gửi' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Dừng' })).toBeTruthy()
    fireEvent.keyDown(box(), { key: 'Enter' })
    release()
    await screen.findByText('12 tháng')
    expect(posts).toHaveLength(1)
  })

  it('không hiện ảnh hay liên kết do AI trả về', async () => {
    history = [message(4, 'ASSISTANT', '![x](https://ke-xau.example/a?d=1) và [bấm đây](https://ke-xau.example)')]
    const { container } = open()
    await screen.findByText(/bấm đây/)
    expect(container.querySelector('img, a[href*="ke-xau"]')).toBeNull()
  })

  it('lỗi xảy ra khi đang ở trang khác thì quay lại vẫn còn câu hỏi', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    failure = { data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
    const first = open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    first.unmount()
    release()
    await new Promise((resolve) => setTimeout(resolve, 20))
    open()
    await screen.findByText('AI đang bận, vui lòng thử lại sau.')
    expect(box().value).toBe('Thời hạn?')
    failure = undefined
    fireEvent.click(screen.getByRole('button', { name: 'Gửi lại' }))
    await screen.findByText('12 tháng')
    expect(box().value).toBe('')
  })

  it('lỗi không đè câu đang gõ dở; Gửi lại gửi đúng câu bị lỗi', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    failure = { data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
    open()
    await ready()
    type('Câu một')
    send()
    type('Câu hai đang gõ')
    release()
    await screen.findByText('AI đang bận, vui lòng thử lại sau.')
    expect(box().value).toBe('Câu hai đang gõ')
    failure = undefined
    fireEvent.click(screen.getByRole('button', { name: 'Gửi lại' }))
    await screen.findByText('12 tháng')
    expect(posts[1].question).toBe('Câu một')
    expect(box().value).toBe('Câu hai đang gõ')
  })

  it('hiện chữ dần trước khi có câu trả lời cuối, rời trang quay lại vẫn thấy', async () => {
    let release = () => {}
    hold = new Promise((resolve) => (release = resolve))
    partial = 'Thời hạn là **12'
    const first = open()
    await ready()
    type('Thời hạn?')
    send()
    await screen.findByText(/Thời hạn là/)
    first.unmount()
    open()
    await screen.findByText(/Thời hạn là/)
    release()
    await screen.findByText('12 tháng')
    expect(screen.queryByText(/\*\*12/)).toBeNull()
  })

  it('bấm Dừng: bỏ phần đang nhận, trả câu hỏi lại ô nhập, không báo lỗi', async () => {
    hold = new Promise(() => {})
    partial = 'Một nửa'
    open()
    await ready()
    type('Thời hạn?')
    send()
    await screen.findByText('Một nửa')
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(box().value).toBe('Thời hạn?'))
    expect(screen.queryByText('Một nửa')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Gửi lại' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Dừng' })).toBeNull()
  })

  it('bấm đúp Dừng không gửi lại câu vừa dừng', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }), { detail: 1 })
    const again = await screen.findByRole('button', { name: 'Gửi' })
    fireEvent.click(again, { detail: 2 })
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(posts).toHaveLength(1)
  })

  const saved = [message(11, 'USER', 'Thời hạn?'), { ...cited, messageId: 12 }]

  it('lỡ mất done nhưng máy chủ đã lưu thì hiện câu trả lời, không mời gửi lại', async () => {
    failure = { data: { message: 'đứt' } }
    open()
    await ready()
    type('Thời hạn?')
    history = saved
    send()
    await screen.findByText('12 tháng')
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Gửi lại' })).toBeNull())
    expect(box().value).toBe('')
  })

  it('dừng muộn mà máy chủ vẫn lưu thì đọc lại sau một lúc sẽ thấy', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(box().value).toBe('Thời hạn?'))
    history = saved // máy chủ lưu xong sau lần đọc đầu
    await screen.findByText('12 tháng', undefined, { timeout: 5000 })
    expect(box().value).toBe('')
  })

  it('câu giống hệt trong lịch sử cũ không bị coi là đã lưu', async () => {
    history = saved
    failure = { data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
    open()
    await ready()
    type('Thời hạn?')
    send()
    await screen.findByRole('button', { name: 'Gửi lại' })
    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.getByRole('button', { name: 'Gửi lại' })).toBeTruthy()
    expect(box().value).toBe('Thời hạn?')
  })
})
