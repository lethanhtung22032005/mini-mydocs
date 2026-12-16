import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { SummaryPanel } from './SummaryPanel'

type Outcome = { status: number; data: unknown }
let replies: Record<string, Outcome[]>
let calls: string[]
let hold: Promise<void> | undefined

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
  replies = { GET: [none], POST: [{ status: 200, data: summary('Bản mới') }] }
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const onPage = vi.fn()
const open = () => render(<SummaryPanel documentId={3} onPage={onPage} />)
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))

describe('Tóm tắt AI', () => {
  it('chưa có thì mời tạo, không tự gọi AI', async () => {
    open()
    await screen.findByRole('button', { name: 'Tạo tóm tắt' })
    expect(calls).toEqual(['GET /documents/3/summary'])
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
})
