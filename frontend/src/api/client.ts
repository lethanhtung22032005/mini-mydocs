import axios, { isAxiosError, type InternalAxiosRequestConfig } from 'axios'

export const api = axios.create({ baseURL: '/api' })

// Chỉ giữ trong bộ nhớ: tải lại trang thì lấy lại bằng cookie refresh_token (HttpOnly)
let accessToken: string | null = null
let sessionExpired: () => void = () => {}
let refreshing: Promise<string> | null = null
let session = 0 // đổi mỗi lần đăng nhập/đăng xuất, để lần làm mới đến muộn không ghi đè

export function setAccessToken(token: string | null) {
  accessToken = token
  session++
}

export function onSessionExpired(handler: () => void) {
  sessionExpired = handler
}

/** Refresh token xoay vòng nên mọi nơi phải dùng chung một lần gọi đang chạy. */
export function refreshAccessToken(): Promise<string> {
  const startedIn = session
  refreshing ??= acrossTabs(async () => {
    const { data } = await api.post<{ accessToken: string }>('/auth/refresh')
    if (startedIn === session) accessToken = data.accessToken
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

/** Hết phiên thật (làm mới cũng 401) thì báo và trả false; lỗi khác thì ném ra. */
async function renewSession(): Promise<boolean> {
  try {
    await refreshAccessToken()
    return true
  } catch (error) {
    // Chỉ 401 mới là hết phiên; mất mạng hay máy chủ lỗi thì cookie vẫn có thể còn dùng được
    if (!isAxiosError(error) || error.response?.status !== 401) throw error
    setAccessToken(null)
    sessionExpired()
    return false
  }
}

/** Như `fetch` tới API (dùng khi cần đọc dần phản hồi), cùng cách gắn và làm mới token với `api`. */
export async function authorizedFetch(path: string, init: RequestInit): Promise<Response> {
  const send = () => {
    const headers = new Headers(init.headers)
    if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`)
    return fetch(`/api${path}`, { ...init, headers })
  }
  const response = await send()
  if (response.status !== 401 || !(await renewSession())) return response
  return send()
}

api.interceptors.request.use((config) => {
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

/** Đăng ký, đăng nhập, làm mới: 401 ở đây không phải do access token hết hạn. */
const PUBLIC = ['/auth/login', '/auth/register', '/auth/refresh']

type Retried = InternalAxiosRequestConfig & { retried?: boolean }

api.interceptors.response.use(undefined, async (error: unknown) => {
  // Tải file (responseType blob) thì body lỗi cũng là Blob: đổi lại để đọc được thông báo của máy chủ
  if (isAxiosError(error) && error.response?.data instanceof Blob) {
    try {
      error.response.data = JSON.parse(await error.response.data.text())
    } catch {
      // không phải JSON thì để nguyên
    }
  }
  if (!isAxiosError(error) || error.response?.status !== 401) throw error
  const config = error.config as Retried | undefined
  if (!config || config.retried || PUBLIC.includes(config.url ?? '')) throw error
  if (!(await renewSession())) throw error
  config.retried = true
  return api(config)
})
