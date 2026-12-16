import axios, { isAxiosError, type InternalAxiosRequestConfig } from 'axios'

export const api = axios.create({ baseURL: '/api' })

// Chỉ giữ trong bộ nhớ: tải lại trang thì lấy lại bằng cookie refresh_token (HttpOnly)
let accessToken: string | null = null
let sessionExpired: () => void = () => {}
let refreshing: Promise<string> | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function onSessionExpired(handler: () => void) {
  sessionExpired = handler
}

/** Refresh token xoay vòng nên mọi nơi phải dùng chung một lần gọi đang chạy. */
export function refreshAccessToken(): Promise<string> {
  refreshing ??= acrossTabs(async () => {
    const { data } = await api.post<{ accessToken: string }>('/auth/refresh')
    accessToken = data.accessToken
    return data.accessToken
  }).finally(() => {
    refreshing = null
  })
  return refreshing
}

/** Các tab dùng chung cookie: không khóa thì tab gửi sau mang token vừa bị thu hồi và bị đăng xuất oan. */
function acrossTabs<T>(run: () => Promise<T>): Promise<T> {
  // Web Locks chỉ có trên HTTPS hoặc localhost
  return navigator.locks ? (navigator.locks.request('mini-mydocs-refresh', run) as Promise<T>) : run()
}

api.interceptors.request.use((config) => {
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

/** Đăng ký, đăng nhập, làm mới: 401 ở đây không phải do access token hết hạn. */
const PUBLIC = ['/auth/login', '/auth/register', '/auth/refresh']

type Retried = InternalAxiosRequestConfig & { retried?: boolean }

api.interceptors.response.use(undefined, async (error: unknown) => {
  if (!isAxiosError(error) || error.response?.status !== 401) throw error
  const config = error.config as Retried | undefined
  if (!config || config.retried || PUBLIC.includes(config.url ?? '')) throw error
  try {
    await refreshAccessToken()
  } catch (refreshError) {
    // Chỉ 401 mới là hết phiên; mất mạng hay máy chủ lỗi thì cookie vẫn có thể còn dùng được
    if (!isAxiosError(refreshError) || refreshError.response?.status !== 401) throw refreshError
    accessToken = null
    sessionExpired()
    throw error
  }
  config.retried = true
  return api(config)
})
