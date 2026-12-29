import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

type Hit = { documentId: number; title: string; pageNumber: number; snippet: string; score: number }

let hits: Hit[]
let failure: { status: number; message: string } | null
let requests: { q: string; limit?: string }[]

const adapter: AxiosAdapter = async (config) => {
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  if (config.url === '/auth/refresh') return reply({ accessToken: 't' })
  if (config.url === '/auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (config.url === '/search') {
    requests.push(config.params)
    if (failure)
      throw new AxiosError('lỗi', undefined, config, null, reply({ message: failure.message }, failure.status))
    return reply({ query: config.params.q, results: hits })
  }
  if (config.url === '/dashboard') {
    return reply({
      totalDocuments: 0,
      readyDocuments: 0,
      failedDocuments: 0,
      usedBytes: 0,
      quotaBytes: 1,
      byCategory: [],
      recentDocuments: [],
      summaries30d: 0,
      questions30d: 0,
    })
  }
  return reply({})
}

beforeEach(() => {
  failure = null
  requests = []
  hits = [
    { documentId: 3, title: 'Hợp đồng thuê', pageNumber: 2, snippet: 'Bên thuê trả tiền thuê nhà', score: 0.9 },
    { documentId: 3, title: 'Hợp đồng thuê', pageNumber: 5, snippet: 'Chấm dứt hợp đồng sớm', score: 0.8 },
    { documentId: 8, title: 'Biên bản', pageNumber: 1, snippet: 'Bàn giao nhà', score: 0.7 },
  ]
  api.defaults.adapter = adapter
})
afterEach(cleanup)

function Where() {
  const { pathname, search } = useLocation()
  return <output aria-label="địa chỉ">{pathname + search}</output>
}

const open = (url: string) =>
  render(
    <MemoryRouter initialEntries={[url]}>
      <App />
      <Where />
    </MemoryRouter>,
  )

describe('Tìm kiếm thông minh', () => {
  it('nhóm kết quả theo tài liệu và liên kết tới đúng trang', async () => {
    open('/search?q=hợp đồng thuê')
    const first = await screen.findByRole('heading', { name: 'Hợp đồng thuê' })
    expect(within(first).getByRole('link').getAttribute('href')).toBe('/documents/3?page=2')
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual([
      'Hợp đồng thuê',
      'Biên bản',
    ])
    expect(screen.getByRole('link', { name: /Trang 5/ }).getAttribute('href')).toBe('/documents/3?page=5')
    expect(screen.getByRole('link', { name: /Trang 1/ }).getAttribute('href')).toBe('/documents/8?page=1')
    expect(requests).toEqual([{ q: 'hợp đồng thuê' }])
  })

  it('tô đậm từ khóa không phân biệt hoa thường, không hiểu từ khóa là biểu thức chính quy', async () => {
    hits = [{ documentId: 3, title: 'T', pageNumber: 1, snippet: 'Hợp đồng (A+) và HỢP ĐỒNG', score: 0.9 }]
    open('/search?q=hợp (a%2B')
    await screen.findByRole('heading', { name: 'T' })
    const marks = document.querySelectorAll('mark')
    expect(Array.from(marks).map((m) => m.textContent)).toEqual(['Hợp', '(A+', 'HỢP'])
  })

  it('gửi từ ô tìm kiếm ở header sang trang kết quả', async () => {
    open('/')
    const box = await screen.findByRole('searchbox', { name: 'Tìm kiếm thông minh' })
    fireEvent.change(box, { target: { value: '  tiền thuê  ' } })
    fireEvent.submit(box.closest('form')!)
    await screen.findByRole('heading', { name: 'Hợp đồng thuê' })
    expect(screen.getByLabelText('địa chỉ').textContent).toBe('/search?q=ti%E1%BB%81n+thu%C3%AA')
    expect(requests).toEqual([{ q: 'tiền thuê' }])
  })

  it('ô trống thì không chuyển trang và không gọi API', async () => {
    open('/')
    const box = await screen.findByRole('searchbox', { name: 'Tìm kiếm thông minh' })
    fireEvent.submit(box.closest('form')!)
    expect(screen.getByLabelText('địa chỉ').textContent).toBe('/')
    expect(requests).toEqual([])
  })

  it('không có kết quả thì báo rõ', async () => {
    hits = []
    open('/search?q=xyz')
    await screen.findByText('Không tìm thấy đoạn nào liên quan')
  })

  it('chưa nhập gì thì hướng dẫn và không gọi API', async () => {
    open('/search')
    await screen.findByText('Nhập nội dung cần tìm vào ô tìm kiếm phía trên')
    expect(requests).toEqual([])
  })

  it('AI bận thì báo lỗi và thử lại được', async () => {
    failure = { status: 503, message: 'AI đang bận, vui lòng thử lại sau.' }
    open('/search?q=abc')
    await screen.findByText('AI đang bận, vui lòng thử lại sau.')
    failure = null
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await screen.findByRole('heading', { name: 'Biên bản' })
    await waitFor(() => expect(requests).toHaveLength(2))
  })

  it('mở kết quả thì mang theo đoạn trích để tô sáng trong PDF', async () => {
    const State = () => <output aria-label="kèm theo">{JSON.stringify(useLocation().state)}</output>
    render(
      <MemoryRouter initialEntries={['/search?q=nh%C3%A0']}>
        <App />
        <State />
      </MemoryRouter>,
    )
    fireEvent.click(await screen.findByRole('link', { name: /Trang 5/ }))
    expect(screen.getByLabelText('kèm theo').textContent).toBe('{"excerpt":"Chấm dứt hợp đồng sớm"}')
  })
})
