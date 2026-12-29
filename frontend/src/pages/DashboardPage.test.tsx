import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let dashboard: Record<string, unknown>
let broken: boolean
let usage: unknown
let usageBroken: boolean

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (config.url === '/auth/refresh') return reply({ accessToken: 't' })
  if (config.url === '/auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (config.url === '/ai-usage') {
    if (usageBroken) throw new AxiosError('lỗi', undefined, config, null, reply({ message: 'Lỗi thống kê' }, 500))
    return reply(usage)
  }
  if (broken) throw new AxiosError('lỗi', undefined, config, null, reply({ message: 'Lỗi máy chủ' }, 500))
  return reply(dashboard)
}

beforeEach(() => {
  broken = false
  usageBroken = false
  usage = {
    quotas: [
      { operation: 'CHAT', used: 5, limit: 50 },
      { operation: 'SUMMARY', used: 20, limit: 20 },
      { operation: 'WIKI', used: 0, limit: 20 },
    ],
    resetAt: '2026-12-28T17:00:00Z',
    days: Array.from({ length: 30 }, (_, i) => ({
      date: new Date(Date.UTC(2026, 10, 29 + i)).toISOString().slice(0, 10),
      chat: i === 29 ? 5 : 0,
      summary: i === 28 ? 20 : 0,
      wiki: i === 28 ? 1 : 0,
      tokens: i === 29 ? 1500 : 0,
    })),
  }
  dashboard = {
    totalDocuments: 12,
    readyDocuments: 10,
    failedDocuments: 2,
    usedBytes: 120 * 1024 * 1024,
    quotaBytes: 500 * 1024 * 1024,
    byCategory: [
      { categoryId: 7, name: 'Học tập', color: '#112233', count: 9 },
      { categoryId: null, name: 'Chưa phân loại', color: '#94A3B8', count: 3 },
    ],
    recentDocuments: [
      {
        id: 3,
        title: 'Hợp đồng',
        category: null,
        pageCount: 5,
        status: 'FAILED',
        sizeBytes: 10,
        createdAt: '2026-12-16T10:00:00Z',
      },
    ],
    summaries30d: 4,
    questions30d: 15,
  }
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = () =>
  render(
    <MemoryRouter initialEntries={['/']}>
      <App />
    </MemoryRouter>,
  )
const card = async (label: string) => (await screen.findByText(label)).closest('section')!

describe('Dashboard', () => {
  it('hiện thẻ chỉ số, danh mục và tài liệu gần đây', async () => {
    open()
    for (const [label, value] of [
      ['Tổng số tài liệu', '12'],
      ['Sẵn sàng', '10'],
      ['Lỗi', '2'],
      ['Dung lượng', '120 MB / 500 MB'],
      ['Bản tóm tắt (30 ngày)', '4'],
      ['Câu hỏi AI (30 ngày)', '15'],
    ]) {
      expect(within(await card(label)).getByText(value)).toBeTruthy()
    }
    const chart = screen.getByRole('list', { name: 'Tài liệu theo danh mục' })
    const rows = within(chart).getAllByRole('listitem')
    expect(rows.map((r) => r.textContent)).toEqual(['Học tập9', 'Chưa phân loại3'])
    expect(screen.getByRole('link', { name: 'Hợp đồng' }).getAttribute('href')).toBe('/documents/3')
    expect(screen.getByRole('link', { name: 'Tải lên tài liệu' }).getAttribute('href')).toBe('/documents')
  })

  it('màn hình cảm ứng: nhấc tay vẫn giữ chú thích của cột vừa chạm', async () => {
    open()
    const turns = await screen.findByRole('img', { name: /^Lượt dùng AI 30 ngày/ })
    fireEvent.pointerEnter(turns.querySelectorAll('[data-day]')[28], { pointerType: 'touch' })
    fireEvent.pointerLeave(turns, { pointerType: 'touch' })
    expect(screen.getByRole('tooltip')).toBeTruthy()
  })

  it('ngày có token mà chưa đếm lượt thì giải thích', async () => {
    open()
    await screen.findByRole('img', { name: /^Lượt dùng AI 30 ngày/ })
    expect(screen.queryByText(/Số lượt chỉ được đếm từ khi/)).toBeNull()
    cleanup()
    const days = (usage as { days: object[] }).days
    usage = {
      ...(usage as object),
      days: days.map((d, i) => (i === 3 ? { ...d, chat: 0, summary: 0, wiki: 0, tokens: 900 } : d)),
    }
    open()
    expect(await screen.findByText(/Số lượt chỉ được đếm từ khi/)).toBeTruthy()
  })

  it('biểu đồ AI 30 ngày: số lượt và token, có bảng số liệu', async () => {
    open()
    const turns = await screen.findByRole('img', { name: /^Lượt dùng AI 30 ngày/ })
    expect(turns.getAttribute('aria-label')).toBe('Lượt dùng AI 30 ngày: tổng 26, cao nhất 21 vào 27/12')
    const tokens = screen.getByRole('img', { name: /^Token ước tính/ })
    expect(tokens.getAttribute('aria-label')).toBe('Token ước tính 30 ngày: tổng 1.500, cao nhất 1.500 vào 28/12')

    const columns = turns.querySelectorAll('[data-day]')
    expect(columns).toHaveLength(30)
    fireEvent.pointerEnter(columns[28])
    const tip = screen.getByRole('tooltip')
    expect(tip.textContent).toContain('27/12')
    expect(tip.textContent).toContain('20 tóm tắt')
    fireEvent.pointerLeave(turns)
    expect(screen.queryByRole('tooltip')).toBeNull()

    const rows = within(screen.getByRole('table', { hidden: true })).getAllByRole('row', { hidden: true })
    // ngày mới nhất đứng đầu, chỉ liệt kê ngày có dùng
    expect(rows.slice(1).map((r) => Array.from(r.children).map((c) => c.textContent))).toEqual([
      ['28/12', '5', '0', '0', '1.500'],
      ['27/12', '0', '20', '1', '0'],
    ])
  })

  it('cột lượt dùng AI tách ba phần theo tỷ lệ, có chú giải', async () => {
    open()
    const turns = await screen.findByRole('img', { name: /Lượt dùng AI 30 ngày/ })
    const parts = (day: number) =>
      Array.from(turns.querySelectorAll<HTMLElement>(`[data-day]:nth-child(${day + 1}) [data-part]`), (part) => [
        part.dataset.part,
        part.style.flexGrow,
      ])
    // ngày 28 có 20 tóm tắt và 1 trang wiki, không có câu hỏi nên không vẽ phần câu hỏi
    expect(parts(28)).toEqual([
      ['wiki', '1'],
      ['summary', '20'],
    ])
    expect(parts(29)).toEqual([['chat', '5']])
    // mỗi phần thấy được ít nhất 2px dù ngày khác cao gấp nhiều lần
    const column = turns.querySelector<HTMLElement>('[data-day]:nth-child(29) > div')!
    expect(column.style.minHeight).toBe('4px')
    const legend = screen.getByRole('list', { name: 'Chú giải' })
    expect(
      within(legend)
        .getAllByRole('listitem')
        .map((li) => li.textContent),
    ).toEqual(['Câu hỏi', 'Tóm tắt', 'Trang wiki'])
  })

  it('30 ngày chưa dùng AI thì nói rõ, không vẽ biểu đồ trống', async () => {
    const days = (usage as { days: object[] }).days
    usage = { ...(usage as object), days: days.map((d) => ({ ...d, chat: 0, summary: 0, wiki: 0, tokens: 0 })) }
    open()
    await screen.findByText('Chưa dùng AI trong 30 ngày qua.')
    expect(screen.queryByRole('img', { name: /30 ngày/ })).toBeNull()
  })

  it('lỗi thống kê AI không làm hỏng phần còn lại và thử lại được', async () => {
    usageBroken = true
    open()
    await screen.findByText('Lỗi thống kê')
    expect(screen.getByText('Tổng số tài liệu')).toBeTruthy()
    usageBroken = false
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await screen.findByRole('img', { name: /^Lượt dùng AI/ })
  })

  it('chưa có tài liệu thì mời tải lên', async () => {
    dashboard = { ...dashboard, totalDocuments: 0, byCategory: [], recentDocuments: [] }
    open()
    const link = await screen.findByRole('link', { name: 'Tải lên tài liệu đầu tiên' })
    expect(link.getAttribute('href')).toBe('/documents')
  })

  it('lỗi máy chủ thì thử lại được', async () => {
    broken = true
    open()
    await screen.findByText('Lỗi máy chủ')
    broken = false
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await screen.findByText('Tổng số tài liệu')
  })
})
