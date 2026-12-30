import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { chosen, forgetChats } from './chatMemory'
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
  const url = config.url!
  // giữ lại yêu cầu chuyển hoặc xóa phiên để thử các thao tác chen giữa
  if (config.method === 'delete' || /^\/chat\/sessions\/\d+$/.test(url)) await gate
  const data = config.data ? JSON.parse(config.data) : undefined
  if (config.method !== 'get') calls.push(`${config.method} ${url}`)
  if (config.method === 'patch') {
    sessions = sessions.map((s) => (url.endsWith(`/${s.sessionId}`) ? { ...s, title: data.title } : s))
    return reply({})
  }
  if (config.method === 'delete') {
    sessions = sessions.filter((s) => !url.endsWith(`/${s.sessionId}`))
    return reply(undefined, 204)
  }
  if (config.method === 'post') {
    sessions = [{ sessionId: 20, documentId: 3, title: null }, ...sessions]
    return reply({ sessionId: 20, messages: [] }, 201)
  }
  if (url === '/chat/sessions') return reply(sessions)
  const chosen = /^\/chat\/sessions\/(\d+)$/.exec(url)?.[1]
  if (chosen) {
    if (!sessions.some((s) => s.sessionId === Number(chosen)))
      throw new AxiosError('lỗi', undefined, config, null, reply({}, 404))
    return reply({ sessionId: Number(chosen), messages: other[Number(chosen)] ?? history })
  }
  const latest = sessions[0]?.sessionId ?? 30
  return reply({ sessionId: latest, messages: other[latest] ?? history })
}
let sessions: { sessionId: number; documentId: number; title: string | null }[]
let other: Record<number, unknown[]>
let calls: string[]
let gate: Promise<void> | undefined

let partial = ''
let signals: AbortSignal[]
const event = (name: string, data: unknown) => `event:${name}\ndata:${JSON.stringify(data)}\n\n`

/** Máy chủ giả của dòng trả lời: gửi `partial` trước, chờ `hold`, rồi gửi done hoặc error. */
const streaming = async (url: string, init: RequestInit) => {
  signals.push(init.signal!)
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
  signals = []
  history = []
  chosen.clear()
  sessions = [{ sessionId: 9, documentId: 3, title: null }]
  other = {}
  calls = []
  gate = undefined
  failure = undefined
  hold = undefined
  answer = cited
  partial = ''
  vi.stubGlobal('fetch', streaming)
  api.defaults.adapter = adapter
})
afterEach(() => {
  forgetChats()
  cleanup()
  vi.unstubAllGlobals()
})

const onPage = vi.fn()
const open = (props: { onPage?: (page: number, excerpt?: string) => void } = { onPage }) =>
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
    // nguồn là chip gọn; đoạn trích hiện khi rê chuột (FR-CHAT-08)
    expect(screen.getByTitle('Thời hạn thuê 12 tháng').textContent).toContain('Hợp đồng · tr. 2')
    fireEvent.click(screen.getByRole('button', { name: '[1] Hợp đồng – trang 2' }))
    expect(onPage).toHaveBeenCalledWith(2, 'Thời hạn thuê 12 tháng')
  })

  it('xem được đoạn trích bằng bàn phím hoặc chạm, không cần rê chuột', async () => {
    history = [cited]
    open({})
    const toggle = await screen.findByRole('button', { name: 'Xem đoạn trích' })
    expect(toggle.getAttribute('aria-expanded')).toBe('false')
    fireEvent.click(toggle)
    expect(screen.getByRole('button', { name: 'Ẩn đoạn trích' }).getAttribute('aria-expanded')).toBe('true')
    expect(screen.getByText('Thời hạn thuê 12 tháng', { selector: 'p' })).toBeTruthy()
  })

  it('ngoài trang tài liệu thì nguồn là liên kết tới đúng trang', async () => {
    history = [cited]
    open({})
    const link = await screen.findByRole('link', { name: '[1] Hợp đồng – trang 2' })
    expect(link.getAttribute('href')).toBe('/documents/3?page=2')
  })

  it('liên kết nguồn mang theo đoạn trích để trang tài liệu tô sáng', async () => {
    const Where = () => <output aria-label="kèm theo">{JSON.stringify(useLocation().state)}</output>
    history = [cited]
    render(
      <MemoryRouter>
        <ChatPanel documentId={3} />
        <Where />
      </MemoryRouter>,
    )
    fireEvent.click(await screen.findByRole('link', { name: '[1] Hợp đồng – trang 2' }))
    expect(screen.getByLabelText('kèm theo').textContent).toBe('{"excerpt":"Thời hạn thuê 12 tháng"}')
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

  it('dừng khi đang gõ câu khác: giữ câu đang gõ, câu vừa dừng gửi lại được', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    type('Câu khác')
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Gửi lại' }))
    await waitFor(() => expect(posts.map((p) => p.question)).toEqual(['Thời hạn?', 'Thời hạn?']))
    expect(box().value).toBe('Câu khác')
  })

  it('đăng xuất thì hủy câu đang trả lời và không giữ lại gì cho người sau', async () => {
    hold = new Promise(() => {})
    partial = 'Một nửa'
    const first = open()
    await ready()
    type('Thời hạn?')
    send()
    await screen.findByText('Một nửa')
    first.unmount()
    forgetChats()
    expect(signals[0].aborted).toBe(true)
    await new Promise((resolve) => setTimeout(resolve, 20))
    open()
    await ready()
    expect(box().value).toBe('')
    expect(screen.queryByText('Một nửa')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Dừng' })).toBeNull()
  })

  it('đang cuộn lên đọc thì chữ mới không kéo xuống; gửi câu mới thì xuống cuối', async () => {
    const scroll = vi.fn()
    Element.prototype.scrollIntoView = scroll
    try {
      history = [message(1, 'USER', 'Cũ'), cited]
      let release = () => {}
      hold = new Promise((resolve) => (release = resolve))
      open()
      await ready()
      const log = screen.getByRole('log')
      Object.defineProperties(log, { scrollHeight: { value: 1000 }, clientHeight: { value: 300 } })
      log.scrollTop = 100
      fireEvent.scroll(log)
      type('Thời hạn?')
      scroll.mockClear()
      send()
      expect(scroll).toHaveBeenCalled()
      log.scrollTop = 100
      fireEvent.scroll(log)
      scroll.mockClear()
      answer = { ...cited, messageId: 5 }
      release()
      await waitFor(() => expect(screen.getAllByText('12 tháng')).toHaveLength(2))
      expect(scroll).not.toHaveBeenCalled()
    } finally {
      delete (Element.prototype as Partial<Element>).scrollIntoView
    }
  })

  it('bấm Gửi hay Dừng bằng bàn phím thì con trỏ về ô nhập, không rơi mất', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    screen.getByRole('button', { name: 'Gửi' }).focus()
    send() // detail = 0 như khi nhấn Enter trên nút
    expect(document.activeElement).toBe(box())
    const stop = screen.getByRole('button', { name: 'Dừng' })
    stop.focus()
    fireEvent.click(stop)
    await screen.findByRole('button', { name: 'Gửi' })
    expect(document.activeElement).toBe(box())
  })

  it('cuộn lên ở phiên này rồi mở phiên khác thì phiên mới vẫn xuống cuối', async () => {
    const scroll = vi.fn()
    Element.prototype.scrollIntoView = scroll
    try {
      sessions = [
        { sessionId: 9, documentId: 3, title: 'Một' },
        { sessionId: 8, documentId: 3, title: 'Hai' },
      ]
      other = {
        9: [message(1, 'USER', 'Ở phiên một')],
        8: [message(2, 'USER', 'Ở phiên hai')], // cùng số tin với phiên một
      }
      open()
      await screen.findByText('Ở phiên một')
      const log = screen.getByRole('log')
      Object.defineProperties(log, { scrollHeight: { value: 1000 }, clientHeight: { value: 300 } })
      log.scrollTop = 100
      fireEvent.scroll(log)
      scroll.mockClear()
      await screen.findByRole('option', { name: 'Hai' })
      fireEvent.change(screen.getByRole('combobox'), { target: { value: '8' } })
      await screen.findByText('Ở phiên hai')
      await waitFor(() => expect(scroll).toHaveBeenCalled()) // hiệu ứng chạy sau khi chữ đã hiện
    } finally {
      delete (Element.prototype as Partial<Element>).scrollIntoView
    }
  })

  it('giữ phím Enter trên nút Dừng không gửi lại câu vừa dừng', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(box().value).toBe('Thời hạn?'))
    fireEvent.keyDown(box(), { key: 'Enter', repeat: true })
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(posts).toHaveLength(1)
  })

  it('ô nhập chỉ có khoảng trắng lúc dừng thì vẫn trả lại câu hỏi', async () => {
    hold = new Promise(() => {})
    open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    type('  ')
    fireEvent.click(screen.getByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(box().value).toBe('Thời hạn?'))
  })

  it('bản nháp ở lần mở trước không làm câu vừa dừng hiện hai nơi', async () => {
    hold = new Promise(() => {})
    const first = open()
    await ready()
    type('Thời hạn?')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    type('nháp cũ')
    first.unmount()
    open()
    fireEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(box().value).toBe('Thời hạn?'))
    expect(screen.queryByRole('button', { name: 'Gửi lại' })).toBeNull()
  })

  it('bấm Gửi lại bằng bàn phím thì con trỏ về ô nhập', async () => {
    failure = { data: { message: 'AI đang bận.' } }
    open()
    await ready()
    type('Thời hạn?')
    send()
    const again = await screen.findByRole('button', { name: 'Gửi lại' })
    again.focus()
    fireEvent.click(again)
    expect(document.activeElement).toBe(box())
  })

  it('báo cho trình đọc màn hình khi có câu trả lời', async () => {
    open()
    await ready()
    expect(screen.queryByText('Đã có câu trả lời.')).toBeNull()
    type('Thời hạn?')
    send()
    expect((await screen.findByText('Đã có câu trả lời.')).getAttribute('aria-live')).toBe('polite')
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

  const picker = () => screen.getByLabelText('Phiên chat') as HTMLSelectElement
  const two = () => {
    sessions = [
      { sessionId: 9, documentId: 3, title: 'Về giá thuê' },
      { sessionId: 8, documentId: 3, title: 'Về thời hạn' },
    ]
    other = { 9: [message(31, 'USER', 'Giá bao nhiêu?')], 8: [message(21, 'USER', 'Hạn đến khi nào?')] }
  }
  const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))

  it('chọn phiên khác thì hiện lịch sử phiên đó và hỏi vào đúng phiên đó, rời trang quay lại vẫn giữ', async () => {
    two()
    const first = open()
    await screen.findByText('Giá bao nhiêu?')
    await screen.findByRole('option', { name: 'Về thời hạn' })
    fireEvent.change(picker(), { target: { value: '8' } })
    await screen.findByText('Hạn đến khi nào?')
    expect(screen.queryByText('Giá bao nhiêu?')).toBeNull()
    first.unmount()
    open()
    await screen.findByText('Hạn đến khi nào?')
    type('Câu nữa')
    send()
    await screen.findByText('12 tháng')
    expect(posts[0].url).toBe('/api/chat/sessions/8/messages/stream')
  })

  it('Chat mới mở phiên trống; đang chờ trả lời thì không đổi phiên được', async () => {
    two()
    hold = new Promise(() => {})
    open()
    await screen.findByText('Giá bao nhiêu?')
    press('Chat mới')
    await screen.findByText('Hãy đặt câu hỏi về nội dung tài liệu này.')
    expect(calls).toEqual(['post /documents/3/chat/sessions'])
    await waitFor(() => expect(picker().value).toBe('20'))
    type('Hỏi')
    send()
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(picker().disabled).toBe(true)
    expect((screen.getByRole('button', { name: 'Chat mới' }) as HTMLButtonElement).disabled).toBe(true)
    press('Dừng')
    await waitFor(() => expect(picker().disabled).toBe(false))
  })

  it('đổi tên phiên đang mở', async () => {
    two()
    open()
    await screen.findByRole('option', { name: 'Về giá thuê' })
    press('Đổi tên phiên')
    fireEvent.change(screen.getByLabelText('Tên phiên'), { target: { value: 'Tiền cọc' } })
    press('Lưu')
    await screen.findByRole('option', { name: 'Tiền cọc' })
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(calls).toEqual(['patch /chat/sessions/9'])
  })

  it('xóa phiên cần xác nhận rồi chuyển sang phiên còn lại', async () => {
    two()
    open()
    await screen.findByRole('option', { name: 'Về giá thuê' })
    press('Xóa phiên')
    press('Hủy')
    expect(calls).toEqual([])
    press('Xóa phiên')
    press('Xóa')
    await screen.findByText('Hạn đến khi nào?')
    expect(calls).toEqual(['delete /chat/sessions/9'])
    expect(screen.queryByRole('option', { name: 'Về giá thuê' })).toBeNull()
  })

  const holdGate = () => {
    let release = () => {}
    gate = new Promise((resolve) => (release = resolve))
    return () => release()
  }

  it('đang chuyển phiên thì không gửi được câu nào vào phiên cũ', async () => {
    two()
    open()
    await screen.findByText('Giá bao nhiêu?')
    await screen.findByRole('option', { name: 'Về thời hạn' })
    const release = holdGate()
    fireEvent.change(picker(), { target: { value: '8' } })
    type('Gửi vội')
    fireEvent.keyDown(box(), { key: 'Enter' })
    expect((screen.getByRole('button', { name: 'Gửi' }) as HTMLButtonElement).disabled).toBe(true)
    release()
    await screen.findByText('Hạn đến khi nào?')
    expect(posts).toHaveLength(0)
    expect(box().value).toBe('Gửi vội')
    send()
    await waitFor(() => expect(posts[0]?.url).toBe('/api/chat/sessions/8/messages/stream'))
  })

  it('đang xóa phiên thì không gửi được', async () => {
    two()
    open()
    await screen.findByRole('option', { name: 'Về giá thuê' })
    const release = holdGate()
    press('Xóa phiên')
    press('Xóa')
    type('Gửi vội')
    fireEvent.keyDown(box(), { key: 'Enter' })
    expect(posts).toHaveLength(0)
    release()
    await screen.findByText('Hạn đến khi nào?')
    expect(posts).toHaveLength(0)
    expect(box().value).toBe('Gửi vội')
  })

  it('phản hồi chuyển phiên về sau khi đã rời trang thì bỏ qua', async () => {
    two()
    const first = open()
    await screen.findByRole('option', { name: 'Về thời hạn' })
    const release = holdGate()
    fireEvent.change(picker(), { target: { value: '8' } })
    first.unmount()
    gate = undefined
    open()
    await screen.findByText('Giá bao nhiêu?')
    release()
    await new Promise((resolve) => setTimeout(resolve, 30))
    expect(chosen.get(3)).toBe(9)
  })
})
