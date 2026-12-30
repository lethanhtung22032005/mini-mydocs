import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { MemoryRouter, useNavigate } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, setAccessToken } from './api/client'
import App from './App'
import { stops } from './documents/chatMemory'

type Reply = { status: number; data?: unknown }
let calls: string[]
let session: boolean
let overrides: Record<string, Reply>

const user = { id: 1, email: 'an@mail.com', fullName: 'Nguyễn Văn An', hasAvatar: false }

const adapter: AxiosAdapter = async (config) => {
  const key = `${config.method!.toUpperCase()} ${config.url}`
  calls.push(key)
  const defaults: Record<string, Reply> = {
    'POST /auth/refresh': session ? { status: 200, data: { accessToken: 't' } } : { status: 401 },
    'POST /auth/login': { status: 200, data: { accessToken: 't' } },
    'GET /auth/me': { status: 200, data: user },
    'POST /auth/register': { status: 201, data: user },
    'POST /auth/logout': { status: 204 },
  }
  const { status, data } = overrides[key] ?? defaults[key] ?? { status: 404 }
  const response = { status, data, config, headers: {}, statusText: '' } as AxiosResponse
  if (status >= 400) throw new AxiosError('lỗi', undefined, config, null, response)
  return response
}

beforeEach(() => {
  calls = []
  session = false
  overrides = {}
  setAccessToken(null)
  sessionStorage.clear()
  api.defaults.adapter = adapter
})
afterEach(cleanup)

const open = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
/** Đăng xuất nằm trong menu người dùng trên header. */
const signOut = () => {
  fireEvent.click(screen.getByRole('button', { name: /^Tài khoản:/ }))
  press('Đăng xuất')
}
const heading = (name: string) => screen.findByRole('heading', { level: 1, name })

async function signIn() {
  await heading('Đăng nhập')
  type('Email', 'an@mail.com')
  type('Mật khẩu', 'Matkhau123')
  press('Đăng nhập')
}

const INTRO = 'Hỏi tài liệu của bạn. Biết câu trả lời nằm ở trang nào.'

describe('trang giới thiệu', () => {
  it('người mới vào trang chủ thấy phần giới thiệu, có lối sang đăng ký', async () => {
    open('/')
    await heading(INTRO)
    fireEvent.click(screen.getByRole('link', { name: 'Đăng ký' }))
    await heading('Đăng ký')
  })

  it('đăng nhập từ trang giới thiệu thì vào Dashboard', async () => {
    open('/')
    await heading(INTRO)
    fireEvent.click(screen.getByRole('link', { name: 'Đăng nhập' }))
    await signIn()
    await heading('Dashboard')
  })

  it('không nháy trang giới thiệu khi còn đang khôi phục phiên', async () => {
    session = true
    open('/')
    expect(screen.queryByRole('heading', { level: 1, name: INTRO })).toBeNull()
    await heading('Dashboard')
  })
})

describe('phiên đăng nhập', () => {
  it('chưa có phiên thì chuyển về đăng nhập, đăng nhập xong quay lại trang định vào', async () => {
    open('/documents')
    await signIn()
    await heading('Tài liệu của tôi')
    expect(screen.getByText('Nguyễn Văn An')).toBeTruthy()
    expect(screen.queryByText('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.')).toBeNull()
  })

  it('còn cookie thì tải lại trang vẫn vào thẳng', async () => {
    session = true
    open('/categories')
    await heading('Danh mục')
    expect(calls.slice(0, 2)).toEqual(['POST /auth/refresh', 'GET /auth/me'])
  })

  it('không kết nối được máy chủ thì có nút thử lại, không đẩy về đăng nhập', async () => {
    overrides['POST /auth/refresh'] = { status: 503 }
    open('/documents')
    await screen.findByRole('button', { name: 'Thử lại' })
    overrides = {}
    session = true
    press('Thử lại')
    await heading('Tài liệu của tôi')
  })

  it('sai mật khẩu thì báo lỗi của máy chủ và ở lại trang', async () => {
    overrides['POST /auth/login'] = { status: 401, data: { message: 'Email hoặc mật khẩu không đúng' } }
    open('/login')
    await signIn()
    expect((await screen.findByRole('alert')).textContent).toContain('Email hoặc mật khẩu không đúng')
    expect((screen.getByLabelText('Email') as HTMLInputElement).value).toBe('an@mail.com')
  })

  it('đăng xuất thì thu hồi token và về đăng nhập', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    signOut()
    await heading('Đăng nhập')
    expect(calls).toContain('POST /auth/logout')
  })

  it('đăng xuất thì hủy câu hỏi AI đang chạy', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    const running = new AbortController()
    stops.set(5, running)
    signOut()
    await heading('Đăng nhập')
    expect(running.signal.aborted).toBe(true)
  })

  it('đăng xuất không thành công thì vẫn ở trong phiên và báo lỗi', async () => {
    session = true
    overrides['POST /auth/logout'] = { status: 503 }
    open('/')
    await heading('Dashboard')
    signOut()
    expect((await screen.findByRole('alert')).textContent).toContain('Chưa đăng xuất được')
    expect(screen.getByRole('heading', { level: 1, name: 'Dashboard' })).toBeTruthy()
  })

  it('người đăng nhập sau khi đăng xuất không bị đưa tới trang của người trước', async () => {
    session = true
    open('/documents')
    await heading('Tài liệu của tôi')
    signOut()
    await signIn()
    await heading('Dashboard')
  })

  it('đăng xuất rồi tải lại đúng trang cũ (bấm quay lại) thì người sau vẫn không bị đưa tới đó', async () => {
    session = true
    const first = open('/documents')
    await heading('Tài liệu của tôi')
    signOut()
    await heading('Đăng nhập')
    session = false
    first.unmount()
    const second = open('/documents')
    await signIn()
    await heading('Dashboard')
    // Đã đăng nhập lại thì lần hết phiên sau vẫn nhớ trang định vào như thường
    second.unmount()
    open('/documents')
    await signIn()
    await heading('Tài liệu của tôi')
  })

  it('phiên được khôi phục bằng cookie thì không còn coi là vừa tự đăng xuất', async () => {
    sessionStorage.setItem('mini-mydocs-signed-out', '1') // đăng xuất ở tab này, rồi đăng nhập lại ở tab khác
    session = true
    const first = open('/documents')
    await heading('Tài liệu của tôi')
    first.unmount()
    session = false
    open('/documents')
    await signIn()
    await heading('Tài liệu của tôi')
  })

  it('trình duyệt chặn sessionStorage thì vẫn đăng nhập, đăng xuất được', async () => {
    const blocked = vi.spyOn(window, 'sessionStorage', 'get').mockImplementation(() => {
      throw new DOMException('chặn', 'SecurityError')
    })
    try {
      open('/login')
      await signIn()
      await heading('Dashboard')
      signOut()
      await heading('Đăng nhập')
    } finally {
      blocked.mockRestore()
    }
  })

  it('yêu cầu cũ trả 401 sau khi đăng xuất không biến thành "phiên hết hạn"', async () => {
    session = true
    open('/documents')
    await heading('Tài liệu của tôi')
    signOut()
    await heading('Đăng nhập')
    session = false
    await act(() => api.get('/documents', { adapter: adapterExpired }).catch(() => {}))
    expect(screen.queryByText('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.')).toBeNull()
  })

  it('phiên hết hạn giữa chừng thì về đăng nhập kèm thông báo', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    session = false
    await api.get('/documents', { adapter: async (config) => adapterExpired(config) }).catch(() => {})
    await screen.findByText('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.')
  })
})

const adapterExpired: AxiosAdapter = async (config) => {
  throw new AxiosError('lỗi', undefined, config, null, { status: 401, config } as AxiosResponse)
}

describe('đăng ký', () => {
  const fill = async (password: string) => {
    open('/register')
    await heading('Đăng ký')
    type('Họ tên', 'Nguyễn Văn An')
    type('Email', 'an@mail.com')
    type('Mật khẩu', password)
    press('Đăng ký')
  }

  it('mật khẩu yếu thì báo tại trường, không gửi request', async () => {
    await fill('abcdefgh')
    expect(screen.getByText('Mật khẩu yếu: cần tối thiểu 8 ký tự, có cả chữ và số')).toBeTruthy()
    expect(calls).not.toContain('POST /auth/register')
  })

  it('thành công thì sang đăng nhập kèm thông báo', async () => {
    await fill('Matkhau123')
    await heading('Đăng nhập')
    expect(screen.getByText('Đăng ký thành công, mời bạn đăng nhập.')).toBeTruthy()
  })

  it('email đã dùng thì báo tại trường email', async () => {
    overrides['POST /auth/register'] = { status: 409, data: { code: 'EMAIL_EXISTS', message: 'Email đã được sử dụng' } }
    await fill('Matkhau123')
    await screen.findByText('Email đã được sử dụng')
    await waitFor(() => expect(screen.getByLabelText('Email').getAttribute('aria-invalid')).toBe('true'))
  })
})

describe('hoàn thiện trải nghiệm', () => {
  it('tiêu đề trình duyệt đổi theo trang', async () => {
    open('/categories')
    await heading('Đăng nhập')
    await waitFor(() => expect(document.title).toBe('Đăng nhập – Mini MyDocs'))
    await signIn()
    await heading('Danh mục')
    await waitFor(() => expect(document.title).toBe('Danh mục – Mini MyDocs'))
    fireEvent.click(screen.getByRole('button', { name: /^Tài khoản:/ }))
    fireEvent.click(screen.getByRole('link', { name: 'Hồ sơ' }))
    await waitFor(() => expect(document.title).toBe('Cài đặt – Mini MyDocs'))
  })

  it('menu màn hình nhỏ đóng bằng phím Escape', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    press('Mở menu')
    fireEvent.keyDown(document.body, { key: 'Escape' })
    expect(screen.getByRole('button', { name: 'Mở menu' }).getAttribute('aria-expanded')).toBe('false')
  })
})

describe('logo và menu người dùng', () => {
  const HOME = 'Mini MyDocs – trang chủ'
  const ACCOUNT = 'Tài khoản: Nguyễn Văn An'
  const clickLogo = () => fireEvent.click(screen.getAllByRole('link', { name: HOME })[0])
  const account = () => screen.getByRole('button', { name: ACCOUNT })

  it('đang đăng nhập: bấm logo về Dashboard', async () => {
    session = true
    open('/categories')
    await heading('Danh mục')
    clickLogo()
    await heading('Dashboard')
    // Đăng xuất ngay sau đó vẫn về trang đăng nhập (US-02.5), không phải trang giới thiệu
    signOut()
    await heading('Đăng nhập')
  })

  it('chưa đăng nhập: bấm logo ở trang đăng nhập về trang giới thiệu, kể cả khi vừa đăng xuất', async () => {
    session = true
    open('/categories')
    await heading('Danh mục')
    signOut()
    await heading('Đăng nhập')
    clickLogo()
    await heading(INTRO)
  })

  it('đăng nhập từ trang giới thiệu, bấm Back rồi đăng xuất thì vẫn về trang đăng nhập', async () => {
    const Back = () => {
      const navigate = useNavigate()
      return <button onClick={() => navigate(-1)}>Quay lại</button>
    }
    render(
      <MemoryRouter initialEntries={['/login']}>
        <Back />
        <App />
      </MemoryRouter>,
    )
    await heading('Đăng nhập')
    clickLogo()
    await heading(INTRO)
    fireEvent.click(screen.getByRole('link', { name: 'Đăng nhập' }))
    await signIn()
    await heading('Dashboard')
    press('Quay lại')
    await heading('Dashboard')
    signOut()
    await heading('Đăng nhập')
  })

  it('đang gõ ở ô khác khi trang Cài đặt tải xong thì không bị giật mất con trỏ', async () => {
    session = true
    overrides['GET /profile'] = {
      status: 200,
      data: { email: user.email, fullName: user.fullName, aiLanguage: 'vi', usedBytes: 0, quotaBytes: 1 },
    }
    open('/')
    await heading('Dashboard')
    fireEvent.click(account())
    fireEvent.click(screen.getByRole('link', { name: 'Đổi mật khẩu' }))
    const search = screen.getByRole('searchbox')
    search.focus()
    await screen.findByLabelText('Mật khẩu hiện tại')
    expect(document.activeElement).toBe(search)
  })

  it('menu người dùng có các mục cài đặt và nút đăng xuất', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    expect(account().getAttribute('aria-expanded')).toBe('false')
    fireEvent.click(account())
    const menu = within(screen.getByRole('navigation', { name: 'Tài khoản' }))
    expect(menu.getByText('an@mail.com')).toBeTruthy()
    expect(menu.getAllByRole('link').map((a) => [a.textContent, a.getAttribute('href')])).toEqual([
      ['Hồ sơ', '/settings#profile'],
      ['Dung lượng và lượt AI', '/settings#usage'],
      ['Đổi mật khẩu', '/settings#password'],
    ])
    fireEvent.click(menu.getByRole('button', { name: 'Đăng xuất' }))
    await heading('Đăng nhập')
    expect(calls).toContain('POST /auth/logout')
  })

  it('sidebar không lặp lại Cài đặt và Đăng xuất', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    const sidebar = within(screen.getByRole('navigation', { name: 'Menu chính' }))
    expect(sidebar.queryByRole('link', { name: 'Cài đặt' })).toBeNull()
    expect(sidebar.queryByRole('button', { name: 'Đăng xuất' })).toBeNull()
  })

  it('chọn một mục thì đóng menu và đưa focus tới đúng phần', async () => {
    session = true
    overrides['GET /profile'] = {
      status: 200,
      data: { email: user.email, fullName: user.fullName, aiLanguage: 'vi', usedBytes: 0, quotaBytes: 1 },
    }
    open('/')
    await heading('Dashboard')
    for (const [name, id] of [
      ['Đổi mật khẩu', 'password'],
      ['Hồ sơ', 'profile'],
    ]) {
      fireEvent.click(account())
      fireEvent.click(screen.getByRole('link', { name }))
      expect(account().getAttribute('aria-expanded')).toBe('false')
      await waitFor(() => expect(document.activeElement?.id).toBe(id))
    }
  })

  it('đóng bằng Escape (trả focus về nút) hoặc khi bấm ra ngoài', async () => {
    session = true
    open('/')
    await heading('Dashboard')
    fireEvent.click(account())
    fireEvent.keyDown(document.body, { key: 'Escape' })
    expect(account().getAttribute('aria-expanded')).toBe('false')
    expect(document.activeElement).toBe(account())
    fireEvent.click(account())
    fireEvent.pointerDown(document.body)
    expect(account().getAttribute('aria-expanded')).toBe('false')
  })

  it('đăng xuất từ menu không thành công thì đóng menu và báo lỗi', async () => {
    session = true
    overrides['POST /auth/logout'] = { status: 503 }
    open('/')
    await heading('Dashboard')
    fireEvent.click(account())
    fireEvent.click(
      within(screen.getByRole('navigation', { name: 'Tài khoản' })).getByRole('button', { name: 'Đăng xuất' }),
    )
    expect((await screen.findByText(/Chưa đăng xuất được/)).getAttribute('role')).toBe('alert')
    expect(account().getAttribute('aria-expanded')).toBe('false')
  })
})
