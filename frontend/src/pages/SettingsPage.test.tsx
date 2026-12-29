import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let calls: { key: string; data?: unknown }[]
let failures: Record<string, { status: number; data: unknown }>
let profile: Record<string, unknown>
let usage: unknown

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  const data = typeof config.data === 'string' ? JSON.parse(config.data) : config.data
  calls.push({ key, data })
  const reply = (body: unknown, status = 200) =>
    ({ status, data: body, config, headers: {}, statusText: '' }) as AxiosResponse
  const failure = failures[key]
  if (failure) throw new AxiosError('lỗi', undefined, config, null, reply(failure.data, failure.status))
  if (key === 'POST /auth/refresh' || key === 'POST /auth/login') return reply({ accessToken: 't' })
  if (key === 'GET /auth/me') return reply({ id: 1, email: 'an@mail.com', fullName: 'An', hasAvatar: false })
  if (key === 'GET /profile') return reply(profile)
  if (key === 'GET /ai-usage') return reply(usage)
  if (key === 'PUT /profile') return reply({ ...profile, ...data })
  if (key === 'GET /profile/avatar') return reply(new Blob(['x']))
  return reply(undefined, 204)
}

beforeEach(() => {
  calls = []
  failures = {}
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
  profile = {
    id: 1,
    email: 'an@mail.com',
    fullName: 'An',
    hasAvatar: false,
    aiLanguage: 'vi',
    usedBytes: 120 * 1024 * 1024,
    quotaBytes: 500 * 1024 * 1024,
  }
  URL.createObjectURL = vi.fn(() => 'blob:anh')
  URL.revokeObjectURL = vi.fn()
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = async () => {
  render(
    <MemoryRouter initialEntries={['/settings']}>
      <App />
    </MemoryRouter>,
  )
  await screen.findByDisplayValue('an@mail.com')
}
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const sent = (key: string) => calls.filter((c) => c.key === key)
const image = (name: string, mime: string, size = 10) => {
  const file = new File(['x'], name, { type: mime })
  Object.defineProperty(file, 'size', { value: size })
  return file
}
const chooseAvatar = (file: File) =>
  fireEvent.change(screen.getByLabelText('Ảnh đại diện'), { target: { files: [file] } })

describe('Cài đặt', () => {
  it('hiện email không sửa được và dung lượng đã dùng', async () => {
    await open()
    expect((screen.getByLabelText('Email') as HTMLInputElement).readOnly).toBe(true)
    expect(screen.getByText('Đã dùng 120 MB / 500 MB')).toBeTruthy()
  })

  it('hiện lượt AI còn lại hôm nay và tổng 30 ngày', async () => {
    await open()
    const card = (await screen.findByText('Sử dụng AI')).closest('section')!
    await within(card).findByText('Đã dùng 5 / 50, còn 45')
    expect(within(card).getByText('Đã dùng 20 / 20, còn 0')).toBeTruthy()
    expect(within(card).getByText('Đã dùng 0 / 20, còn 20')).toBeTruthy()
    expect((within(card).getByRole('progressbar', { name: 'Câu hỏi đã dùng' }) as HTMLProgressElement).value).toBe(5)
    expect(within(card).getByText(/00:00/)).toBeTruthy()
    expect(within(card).getByText('30 ngày qua: 5 câu hỏi, 20 tóm tắt, 1 trang wiki, khoảng 1.500 token.')).toBeTruthy()
  })

  it('lỗi thống kê AI vẫn sửa được hồ sơ', async () => {
    failures['GET /ai-usage'] = { status: 500, data: { message: 'Lỗi thống kê' } }
    await open()
    await screen.findByText('Lỗi thống kê')
    expect(screen.getByRole('button', { name: 'Lưu' })).toBeTruthy()
  })

  it('lưu họ tên, ngôn ngữ và ảnh; header đổi theo', async () => {
    await open()
    type('Họ tên', 'Bình')
    type('Ngôn ngữ AI', 'ja')
    chooseAvatar(image('a.png', 'image/png', 1024 * 1024))
    press('Lưu')
    await screen.findByText('Đã lưu hồ sơ.')
    expect(sent('PUT /profile')[0].data).toEqual({ fullName: 'Bình', aiLanguage: 'ja' })
    expect((sent('POST /profile/avatar')[0].data as FormData).get('file')).toBeTruthy()
    const header = screen.getByRole('banner')
    await within(header).findByText('Bình')
    await waitFor(() => expect(within(header).getByRole('img').getAttribute('src')).toBe('blob:anh'))
  })

  it('ảnh GIF hoặc quá 2 MB bị từ chối, không gửi', async () => {
    await open()
    chooseAvatar(image('a.gif', 'image/gif'))
    expect(screen.getByText('Chỉ nhận ảnh JPG hoặc PNG.')).toBeTruthy()
    chooseAvatar(image('a.jpg', 'image/jpeg', 2 * 1024 * 1024 + 1))
    expect(screen.getByText('Ảnh vượt quá 2 MB.')).toBeTruthy()
    press('Lưu')
    await screen.findByText('Đã lưu hồ sơ.')
    expect(sent('POST /profile/avatar')).toHaveLength(0)
  })

  it('mật khẩu yếu hoặc nhập lại không khớp thì không gửi', async () => {
    await open()
    type('Mật khẩu hiện tại', 'Matkhau123')
    type('Mật khẩu mới', 'abc')
    type('Nhập lại mật khẩu mới', 'abd')
    press('Đổi mật khẩu')
    expect(screen.getByText('Mật khẩu yếu: cần tối thiểu 8 ký tự, có cả chữ và số')).toBeTruthy()
    expect(screen.getByText('Mật khẩu nhập lại không khớp')).toBeTruthy()
    expect(sent('PUT /profile/password')).toHaveLength(0)
  })

  it('mật khẩu hiện tại sai thì báo tại trường', async () => {
    failures['PUT /profile/password'] = {
      status: 400,
      data: { message: 'Dữ liệu không hợp lệ', details: { currentPassword: 'Mật khẩu hiện tại không đúng' } },
    }
    await open()
    type('Mật khẩu hiện tại', 'sai12345')
    type('Mật khẩu mới', 'Matkhaumoi1')
    type('Nhập lại mật khẩu mới', 'Matkhaumoi1')
    press('Đổi mật khẩu')
    await screen.findByText('Mật khẩu hiện tại không đúng')
  })

  it('đổi xong thì giữ nguyên phiên, không đăng nhập lại', async () => {
    await open()
    type('Mật khẩu hiện tại', 'Matkhau123')
    type('Mật khẩu mới', 'Matkhaumoi1')
    type('Nhập lại mật khẩu mới', 'Matkhaumoi1')
    press('Đổi mật khẩu')
    await screen.findByText('Đã đổi mật khẩu.')
    expect(sent('POST /auth/login')).toHaveLength(0)
    expect((screen.getByLabelText('Mật khẩu hiện tại') as HTMLInputElement).value).toBe('')
  })
})
