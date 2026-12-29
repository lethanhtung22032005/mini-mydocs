import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let calls: { key: string; body?: unknown }[]
let items: { id: number; name: string; color: string; documentCount: number }[]
let failures: Record<string, { status: number; message: string }>

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push({ key, body: typeof config.data === 'string' ? JSON.parse(config.data) : undefined })
  const reply = (data: unknown, status = 200) =>
    ({ status, data, config, headers: {}, statusText: '' }) as AxiosResponse
  const failure = failures[key]
  if (failure) throw new AxiosError('lỗi', undefined, config, null, reply(failure, failure.status))
  if (key === 'POST /auth/refresh') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'a@b.c', fullName: 'An', hasAvatar: false })
  if (key === 'GET /categories') return reply({ items, uncategorizedCount: 4 })
  return reply({}, 200)
}

beforeEach(() => {
  calls = []
  failures = {}
  items = [{ id: 7, name: 'Công việc', color: '#4F46E5', documentCount: 2 }]
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = async () => {
  render(
    <MemoryRouter initialEntries={['/categories']}>
      <App />
    </MemoryRouter>,
  )
  await screen.findByRole('heading', { level: 1, name: 'Danh mục' })
  await screen.findByText('Chưa phân loại')
}
const card = (name: string) => screen.getByText(name).closest('li')!
const dialog = () => screen.getByRole('dialog')
const fill = (name: string) =>
  fireEvent.change(within(dialog()).getByLabelText('Tên danh mục'), { target: { value: name } })
const save = () => fireEvent.click(within(dialog()).getByRole('button', { name: 'Lưu' }))

describe('Danh mục', () => {
  it('hiện số tài liệu từng danh mục, mục Chưa phân loại và liên kết lọc', async () => {
    await open()
    expect(within(card('Công việc')).getByText('2 tài liệu')).toBeTruthy()
    expect(within(card('Chưa phân loại')).getByText('4 tài liệu')).toBeTruthy()
    expect(within(card('Công việc')).getByRole('link').getAttribute('href')).toBe('/documents?categoryId=7')
    expect(within(card('Chưa phân loại')).getByRole('link').getAttribute('href')).toBe('/documents?categoryId=none')
  })

  it('tạo danh mục với một trong 10 màu rồi tải lại', async () => {
    await open()
    fireEvent.click(screen.getByRole('button', { name: 'Thêm danh mục' }))
    expect(within(dialog()).getAllByRole('radio')).toHaveLength(10)
    fill('  Học tập ')
    fireEvent.click(within(dialog()).getByRole('radio', { name: 'Đỏ' }))
    save()
    await screen.findByText('Đã tạo danh mục.')
    expect(calls.find((c) => c.key === 'POST /categories')!.body).toEqual({ name: 'Học tập', color: '#DC2626' })
    await waitFor(() => expect(calls.filter((c) => c.key === 'GET /categories')).toHaveLength(2))
  })

  it('tên trống thì không gửi; tên trùng thì giữ hộp thoại và báo lỗi của máy chủ', async () => {
    failures['POST /categories'] = { status: 409, message: 'Tên danh mục đã tồn tại' }
    await open()
    fireEvent.click(screen.getByRole('button', { name: 'Thêm danh mục' }))
    fill('   ')
    save()
    await screen.findByText('Vui lòng nhập tên danh mục')
    expect(calls.some((c) => c.key === 'POST /categories')).toBe(false)
    fill('Công việc')
    save()
    await screen.findByText('Tên danh mục đã tồn tại')
    expect(dialog()).toBeTruthy()
  })

  it('sửa giữ nguyên màu đang có kể cả màu ngoài bảng', async () => {
    items[0].color = '#123456'
    await open()
    fireEvent.click(within(card('Công việc')).getByRole('button', { name: 'Sửa danh mục Công việc' }))
    fill('Việc')
    save()
    await screen.findByText('Đã lưu danh mục.')
    expect(calls.find((c) => c.key === 'PUT /categories/7')!.body).toEqual({ name: 'Việc', color: '#123456' })
  })

  it('xóa phải xác nhận và nói rõ tài liệu không mất', async () => {
    await open()
    fireEvent.click(within(card('Công việc')).getByRole('button', { name: 'Xóa danh mục Công việc' }))
    expect(dialog().textContent).toContain('2 tài liệu sẽ chuyển về “Chưa phân loại”')
    fireEvent.click(within(dialog()).getByRole('button', { name: 'Xóa danh mục' }))
    await screen.findByText('Đã xóa danh mục.')
    expect(calls.some((c) => c.key === 'DELETE /categories/7')).toBe(true)
  })

  it('lỗi tải thì thử lại được', async () => {
    failures['GET /categories'] = { status: 500, message: 'Lỗi hệ thống' }
    render(
      <MemoryRouter initialEntries={['/categories']}>
        <App />
      </MemoryRouter>,
    )
    await screen.findByText('Lỗi hệ thống')
    failures = {}
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    await screen.findByText('Chưa phân loại')
  })
})
