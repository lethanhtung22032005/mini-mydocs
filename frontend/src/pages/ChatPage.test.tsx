import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

type Session = {
  sessionId: number
  scope: string
  documentId: number | null
  scopeName: string | null
  title: string | null
  updatedAt: string
}

let calls: { key: string; params?: unknown }[]
let ready: { id: number; title: string }[]
let sessions: Session[]
let posted: unknown[]
let failures: Record<string, number>

const now = new Date().toISOString()
const old = '2026-01-05T08:00:00Z'

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({ key, params: config.params })
  const reply = (data: unknown) => ({ status: 200, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (failures[key]) {
    const status = failures[key]
    throw new AxiosError('lỗi', undefined, config, null, {
      status,
      data: { message: `Lỗi ${status}` },
      config,
      headers: {},
      statusText: '',
    } as AxiosResponse)
  }
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /documents') return reply({ items: ready, totalItems: ready.length, totalPages: 1 })
  if (key === 'GET /categories') return reply({ items: [{ id: 7, name: 'Hợp đồng', documentCount: 2 }] })
  if (key === 'GET /chat/sessions') return reply(sessions)
  if (key === 'POST /chat/sessions') {
    posted.push(JSON.parse(config.data))
    sessions = [
      { sessionId: 40, scope: 'MULTI', documentId: null, scopeName: '2 tài liệu', title: null, updatedAt: now },
      ...sessions,
    ]
    return reply({ sessionId: 40, messages: [] })
  }
  if (key === 'POST /documents/5/chat/sessions') {
    sessions = [
      { sessionId: 41, scope: 'DOCUMENT', documentId: 5, scopeName: null, title: null, updatedAt: now },
      ...sessions,
    ]
    return reply({ sessionId: 41, messages: [] })
  }
  if (key === 'GET /documents/3/chat') return reply({ sessionId: 31, messages: [] })
  if (key === 'PATCH /chat/sessions/30') {
    sessions = sessions.map((s) => (s.sessionId === 30 ? { ...s, title: JSON.parse(config.data).title } : s))
    return reply(undefined)
  }
  if (config.method === 'delete') {
    sessions = sessions.filter((s) => !config.url!.endsWith(`/${s.sessionId}`))
    return reply(undefined)
  }
  return reply({ sessionId: Number(config.url!.split('/').pop()), messages: [] })
}

beforeEach(() => {
  calls = []
  posted = []
  failures = {}
  sessions = [
    { sessionId: 31, scope: 'DOCUMENT', documentId: 3, scopeName: null, title: 'Thời hạn?', updatedAt: now },
    {
      sessionId: 30,
      scope: 'CATEGORY',
      documentId: null,
      scopeName: 'Danh mục: Hợp đồng',
      title: 'Giá thuê?',
      updatedAt: old,
    },
  ]
  ready = [
    { id: 3, title: 'Hợp đồng thuê nhà' },
    { id: 5, title: 'Giáo trình' },
  ]
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = (path = '/chat') =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const list = () => screen.findByRole('navigation', { name: 'Phiên chat' })

describe('Trang AI Chat', () => {
  it('liệt kê mọi phiên theo nhóm thời gian, kèm phạm vi', async () => {
    open()
    const nav = await list()
    await within(nav).findByText('Thời hạn?')
    expect(within(nav).getByText('Hôm nay')).toBeTruthy()
    expect(within(nav).getByText('Trước đó')).toBeTruthy()
    expect(within(nav).getByText('Hợp đồng thuê nhà')).toBeTruthy() // phiên một tài liệu ghi tên tài liệu
    expect(within(nav).getByText('Danh mục: Hợp đồng')).toBeTruthy()
    expect(calls.find((c) => c.key === 'GET /documents')?.params).toEqual({ status: 'READY', size: 100 })
    // chưa chọn phiên thì hiện form tạo phiên mới, không mở phiên nào
    expect(screen.getByRole('button', { name: 'Bắt đầu hỏi' })).toBeTruthy()
    expect(calls.some((c) => /^GET \/chat\/sessions\/\d+$/.test(c.key))).toBe(false)
  })

  it('bấm một phiên thì mở hội thoại ở khung bên phải', async () => {
    open()
    fireEvent.click(await within(await list()).findByText('Giá thuê?'))
    await screen.findByLabelText('Câu hỏi')
    expect(calls.map((c) => c.key)).toContain('GET /chat/sessions/30')
    expect(screen.getByRole('heading', { name: 'Giá thuê?' })).toBeTruthy()
  })

  it('mở thẳng phiên theo ?session=', async () => {
    open('/chat?session=31')
    await screen.findByLabelText('Câu hỏi')
    expect(calls.map((c) => c.key)).toContain('GET /chat/sessions/31')
  })

  it('đường dẫn cũ ?document= mở phiên gần nhất của tài liệu', async () => {
    open('/chat?document=3')
    await screen.findByLabelText('Câu hỏi')
    expect(calls.map((c) => c.key)).toContain('GET /documents/3/chat')
    await screen.findByRole('heading', { name: 'Thời hạn?' })
  })

  it('đường dẫn cũ tới tài liệu không mở được thì báo lỗi và vẫn dùng được trang', async () => {
    failures['GET /documents/9/chat'] = 404
    open('/chat?document=9')
    await screen.findByText('Lỗi 404')
    await screen.findByRole('button', { name: 'Bắt đầu hỏi' })
    await within(await list()).findByText('Thời hạn?')
  })

  it('đọc lại danh sách phiên lỗi thì giữ nguyên khung chat', async () => {
    open('/chat?session=30')
    await screen.findByLabelText('Câu hỏi')
    failures['GET /chat/sessions'] = 500
    press('Đổi tên phiên')
    fireEvent.change(screen.getByLabelText('Tên phiên'), { target: { value: 'Tiền cọc' } })
    press('Lưu')
    await waitFor(() => expect(calls.filter((c) => c.key === 'GET /chat/sessions').length).toBeGreaterThan(1))
    expect(screen.getByLabelText('Câu hỏi')).toBeTruthy()
  })

  it('xóa phiên đã bị xóa ở nơi khác thì coi như đã xóa', async () => {
    open('/chat?session=30')
    await screen.findByLabelText('Câu hỏi')
    failures['DELETE /chat/sessions/30'] = 404
    press('Xóa phiên')
    press('Xóa')
    await screen.findByRole('button', { name: 'Bắt đầu hỏi' })
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('phiên mới trên một tài liệu', async () => {
    open('/chat?session=30')
    await screen.findByLabelText('Câu hỏi')
    press('Cuộc trò chuyện mới')
    expect((screen.getByRole('button', { name: 'Bắt đầu hỏi' }) as HTMLButtonElement).disabled).toBe(true)
    fireEvent.change(screen.getByLabelText('Tài liệu'), { target: { value: '5' } })
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(calls.map((c) => c.key)).toContain('POST /documents/5/chat/sessions')
    await within(await list()).findByText('Giáo trình')
  })

  it('phiên mới trên nhiều tài liệu', async () => {
    open()
    await list()
    press('Nhiều tài liệu')
    fireEvent.click(screen.getByLabelText('Hợp đồng thuê nhà'))
    fireEvent.click(screen.getByLabelText('Giáo trình'))
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(posted).toEqual([{ documentIds: [3, 5] }])
    expect(calls.map((c) => c.key)).toContain('GET /chat/sessions/40')
  })

  it('phiên mới trên toàn bộ thư viện', async () => {
    open()
    await list()
    press('Toàn bộ thư viện')
    expect(screen.getByText(/mọi tài liệu sẵn sàng/)).toBeTruthy()
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(posted).toEqual([{ library: true }])
  })

  it('phiên mới theo danh mục', async () => {
    open()
    await list()
    press('Nhiều tài liệu')
    fireEvent.click(screen.getByLabelText('Theo danh mục'))
    await screen.findByRole('option', { name: 'Hợp đồng' })
    fireEvent.change(screen.getByLabelText('Danh mục'), { target: { value: '7' } })
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(posted).toEqual([{ categoryId: 7 }])
  })

  it('đổi tên và xóa phiên sau khi xác nhận', async () => {
    open('/chat?session=30')
    await screen.findByLabelText('Câu hỏi')
    press('Đổi tên phiên')
    fireEvent.change(screen.getByLabelText('Tên phiên'), { target: { value: 'Tiền cọc' } })
    press('Lưu')
    await within(await list()).findByText('Tiền cọc')
    press('Xóa phiên')
    press('Xóa')
    await screen.findByRole('button', { name: 'Bắt đầu hỏi' })
    expect(calls.map((c) => c.key)).toContain('DELETE /chat/sessions/30')
    await waitFor(() => expect(screen.queryByText('Tiền cọc')).toBeNull())
  })

  it('chưa có tài liệu sẵn sàng và chưa có phiên thì dẫn tới trang tài liệu', async () => {
    ready = []
    sessions = []
    open()
    await screen.findByText('Chưa có tài liệu nào sẵn sàng để hỏi đáp.')
    expect(screen.getByRole('link', { name: 'Về Tài liệu của tôi' })).toBeTruthy()
  })
})
