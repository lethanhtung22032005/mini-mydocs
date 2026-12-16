import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import type { AxiosAdapter, AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let calls: { key: string; params?: unknown }[]
let ready: { id: number; title: string }[]

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({ key, params: config.params })
  const reply = (data: unknown) => ({ status: 200, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /documents') return reply({ items: ready, totalItems: ready.length, totalPages: 1 })
  return reply({ sessionId: 1, messages: [] })
}

beforeEach(() => {
  calls = []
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
})
