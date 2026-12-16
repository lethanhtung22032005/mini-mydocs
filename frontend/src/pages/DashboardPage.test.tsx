import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let dashboard: Record<string, unknown>
let broken: boolean

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (config.url === '/auth/refresh') return reply({ accessToken: 't' })
  if (config.url === '/auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (broken) throw new AxiosError('lỗi', undefined, config, null, reply({ message: 'Lỗi máy chủ' }, 500))
  return reply(dashboard)
}

beforeEach(() => {
  broken = false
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
