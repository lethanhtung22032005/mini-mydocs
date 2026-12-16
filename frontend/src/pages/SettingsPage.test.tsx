import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import App from '../App'

let calls: { key: string; data?: unknown }[]
let failures: Record<string, { status: number; data: unknown }>
let profile: Record<string, unknown>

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
  if (key === 'PUT /profile') return reply({ ...profile, ...data })
  if (key === 'GET /profile/avatar') return reply(new Blob(['x']))
  return reply(undefined, 204)
}

beforeEach(() => {
  calls = []
  failures = {}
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

  it('lưu họ tên, ngôn ngữ và ảnh; header đổi theo', async () => {
    await open()
    type('Họ tên', 'Bình')
    type('Ngôn ngữ AI', 'en')
    chooseAvatar(image('a.png', 'image/png', 1024 * 1024))
    press('Lưu')
    await screen.findByText('Đã lưu hồ sơ.')
    expect(sent('PUT /profile')[0].data).toEqual({ fullName: 'Bình', aiLanguage: 'en' })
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

  it('đổi xong thì đăng nhập lại bằng mật khẩu mới để giữ phiên này', async () => {
    await open()
    type('Mật khẩu hiện tại', 'Matkhau123')
    type('Mật khẩu mới', 'Matkhaumoi1')
    type('Nhập lại mật khẩu mới', 'Matkhaumoi1')
    press('Đổi mật khẩu')
    await screen.findByText('Đã đổi mật khẩu.')
    expect(sent('POST /auth/login')[0].data).toEqual({ email: 'an@mail.com', password: 'Matkhaumoi1' })
    expect((screen.getByLabelText('Mật khẩu hiện tại') as HTMLInputElement).value).toBe('')
  })
})
