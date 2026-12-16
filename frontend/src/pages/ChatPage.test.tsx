import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import type { AxiosAdapter, AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let calls: { key: string; params?: unknown }[]
let ready: { id: number; title: string }[]
let sessions: { sessionId: number; scope: string; scopeName: string | null; title: string | null }[]
let posted: unknown[]

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({ key, params: config.params })
  const reply = (data: unknown) => ({ status: 200, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /documents') return reply({ items: ready, totalItems: ready.length, totalPages: 1 })
  if (key === 'GET /categories') return reply({ items: [{ id: 7, name: 'Hợp đồng', documentCount: 2 }] })
  if (key === 'GET /chat/sessions') return reply(sessions)
  if (key === 'POST /chat/sessions') {
    posted.push(JSON.parse(config.data))
    sessions = [{ sessionId: 40, scope: 'MULTI', scopeName: '2 tài liệu', title: null }, ...sessions]
    return reply({ sessionId: 40, messages: [] })
  }
  if (config.method === 'delete') {
    sessions = sessions.filter((s) => !config.url!.endsWith(`/${s.sessionId}`))
    return reply(undefined)
  }
  return reply({ sessionId: 1, messages: [] })
}

beforeEach(() => {
  calls = []
  posted = []
  sessions = [{ sessionId: 30, scope: 'CATEGORY', scopeName: 'Danh mục: Hợp đồng', title: 'Giá thuê?' }]
  ready = [
    { id: 3, title: 'Hợp đồng' },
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
const picker = () => screen.findByLabelText('Tài liệu') as Promise<HTMLSelectElement>

describe('Trang AI Chat', () => {
  it('chỉ chọn tài liệu sẵn sàng, chọn xong mới mở phiên', async () => {
    open()
    const select = await picker()
    expect(calls.find((c) => c.key === 'GET /documents')?.params).toEqual({ status: 'READY', size: 100 })
    expect(calls.some((c) => c.key.endsWith('/chat'))).toBe(false)
    fireEvent.change(select, { target: { value: '5' } })
    await screen.findByLabelText('Câu hỏi')
    expect(calls.map((c) => c.key)).toContain('GET /documents/5/chat')
  })

  it('nhớ tài liệu đang chọn trên URL', async () => {
    open('/chat?document=3')
    expect((await picker()).value).toBe('3')
    await screen.findByLabelText('Câu hỏi')
  })

  it('chưa có tài liệu sẵn sàng thì dẫn tới trang tài liệu', async () => {
    ready = []
    open()
    await screen.findByText('Chưa có tài liệu nào sẵn sàng để hỏi đáp.')
    expect(screen.getByRole('link', { name: 'Về Tài liệu của tôi' })).toBeTruthy()
  })

  const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
  const many = async () => {
    open('/chat?mode=many')
    await screen.findByRole('option', { name: 'Giá thuê?' })
  }

  it('hỏi trên nhiều tài liệu: chọn tài liệu rồi mới tạo phiên', async () => {
    await many()
    expect((screen.getByRole('button', { name: 'Bắt đầu hỏi' }) as HTMLButtonElement).disabled).toBe(true)
    fireEvent.click(screen.getByLabelText('Hợp đồng'))
    fireEvent.click(screen.getByLabelText('Giáo trình'))
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(posted).toEqual([{ documentIds: [3, 5] }])
    expect(calls.map((c) => c.key)).toContain('GET /chat/sessions/40')
  })

  it('hỏi theo danh mục', async () => {
    await many()
    fireEvent.click(screen.getByLabelText('Theo danh mục'))
    fireEvent.change(screen.getByLabelText('Danh mục'), { target: { value: '7' } })
    press('Bắt đầu hỏi')
    await screen.findByLabelText('Câu hỏi')
    expect(posted).toEqual([{ categoryId: 7 }])
  })

  it('mở lại phiên cũ và xóa phiên sau khi xác nhận', async () => {
    await many()
    fireEvent.change(screen.getByLabelText('Phiên đã có'), { target: { value: '30' } })
    await screen.findByLabelText('Câu hỏi')
    press('Xóa phiên')
    press('Xóa')
    await screen.findByRole('button', { name: 'Bắt đầu hỏi' })
    expect(calls.map((c) => c.key)).toContain('DELETE /chat/sessions/30')
    expect(screen.queryByRole('option', { name: 'Giá thuê?' })).toBeNull()
  })
})
