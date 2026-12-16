import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { ChatPanel } from './ChatPanel'

let posts: { url: string; question: string }[]
let history: unknown[]
let failure: { status: number; data: unknown } | undefined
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
  if (config.method === 'get') return reply({ sessionId: 9, messages: history })
  posts.push({ url: config.url!, question: JSON.parse(config.data).question })
  await hold
  if (failure) throw new AxiosError('lỗi', undefined, config, null, reply(failure.data, failure.status))
  return reply(answer)
}

beforeEach(() => {
  posts = []
  history = []
  failure = undefined
  hold = undefined
  answer = cited
  api.defaults.adapter = adapter
})
afterEach(cleanup)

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
    expect(posts).toEqual([{ url: '/chat/sessions/9/messages', question: 'Thời hạn?' }])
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
    failure = { status: 503, data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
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
    expect((screen.getByRole('button', { name: 'Gửi' }) as HTMLButtonElement).disabled).toBe(true)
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
    failure = { status: 503, data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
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
    failure = { status: 503, data: { message: 'AI đang bận, vui lòng thử lại sau.' } }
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
})
