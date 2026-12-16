import { AxiosError, type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, onSessionExpired, refreshAccessToken, setAccessToken } from './client'

type Reply = { status: number; data?: unknown }
let calls: { url: string; auth: string | undefined }[] = []

function server(handle: (url: string, auth: string | undefined) => Reply) {
  const adapter: AxiosAdapter = async (config: InternalAxiosRequestConfig) => {
    const auth = config.headers.Authorization as string | undefined
    calls.push({ url: config.url!, auth })
    const { status, data } = handle(config.url!, auth)
    const response = { status, data, config, headers: {}, statusText: '' } as AxiosResponse
    if (status >= 400) throw new AxiosError('lỗi', undefined, config, null, response)
    return response
  }
  api.defaults.adapter = adapter
}

const expiring = (url: string, auth: string | undefined): Reply => {
  if (url === '/auth/refresh') return { status: 200, data: { accessToken: 'mới' } }
  return auth === 'Bearer mới' ? { status: 200, data: 'ok' } : { status: 401 }
}

beforeEach(() => {
  calls = []
  setAccessToken('cũ')
})

describe('api client', () => {
  it('gắn access token vào request', async () => {
    server(() => ({ status: 200 }))
    await api.get('/documents')
    expect(calls[0].auth).toBe('Bearer cũ')
  })

  it('gặp 401 thì làm mới token rồi gửi lại', async () => {
    server(expiring)
    await expect(api.get('/documents')).resolves.toMatchObject({ data: 'ok' })
    expect(calls.map((c) => c.url)).toEqual(['/documents', '/auth/refresh', '/documents'])
  })

  it('nhiều request cùng gặp 401 chỉ làm mới một lần (refresh token xoay vòng)', async () => {
    server(expiring)
    await Promise.all([api.get('/documents'), api.get('/categories'), api.get('/profile')])
    expect(calls.filter((c) => c.url === '/auth/refresh')).toHaveLength(1)
  })

  it('làm mới thất bại thì báo hết phiên và trả lỗi gốc', async () => {
    const expired = vi.fn()
    onSessionExpired(expired)
    server(() => ({ status: 401 }))
    await expect(api.get('/documents')).rejects.toMatchObject({ config: { url: '/documents' } })
    expect(expired).toHaveBeenCalledTimes(1)
  })

  it('chỉ gửi lại một lần dù vẫn 401', async () => {
    server((url) => (url === '/auth/refresh' ? { status: 200, data: { accessToken: 'mới' } } : { status: 401 }))
    await expect(api.get('/documents')).rejects.toBeTruthy()
    expect(calls).toHaveLength(3)
  })

  it('401 của đăng nhập là sai mật khẩu, không làm mới token', async () => {
    server(() => ({ status: 401 }))
    await expect(api.post('/auth/login', {})).rejects.toBeTruthy()
    expect(calls).toHaveLength(1)
  })

  it('mất mạng hay lỗi 5xx khi làm mới thì không coi là hết phiên', async () => {
    const expired = vi.fn()
    onSessionExpired(expired)
    server((url) => ({ status: url === '/auth/refresh' ? 503 : 401 }))
    await expect(api.get('/documents')).rejects.toMatchObject({ config: { url: '/auth/refresh' } })
    expect(expired).not.toHaveBeenCalled()
  })

  it('làm mới dưới khóa dùng chung giữa các tab', async () => {
    const request = vi.fn((_name: string, run: () => Promise<unknown>) => run())
    vi.stubGlobal('navigator', { locks: { request } })
    server(expiring)
    await api.get('/documents')
    expect(request).toHaveBeenCalledWith('mini-mydocs-refresh', expect.any(Function))
    vi.unstubAllGlobals()
  })
})

describe('đăng xuất khi đang làm mới', () => {
  it('kết quả làm mới đến muộn không được ghi lại token', async () => {
    server((url) => (url === '/auth/refresh' ? { status: 200, data: { accessToken: 'mới' } } : { status: 200 }))
    const pending = refreshAccessToken()
    setAccessToken(null)
    await pending
    await api.get('/documents')
    expect(calls.at(-1)!.auth).toBeUndefined()
  })
})
