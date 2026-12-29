import { isAxiosError } from 'axios'
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { api, onSessionExpired, refreshAccessToken, setAccessToken } from '../api/client'
import { errorMessage } from '../api/errors'
import { forgetChats } from '../documents/chatMemory'
import { AuthContext, type Session, type User } from './context'

const loadUser = async (): Promise<Session> => ({ status: 'signedIn', user: (await api.get<User>('/auth/me')).data })

/** Còn nhớ "vừa tự đăng xuất" khi trang được tải lại, để người đăng nhập sau không bị đưa tới trang của người trước. */
const SIGNED_OUT = 'mini-mydocs-signed-out'
const signedOut = {
  get: () => ignoreBlocked(() => sessionStorage.getItem(SIGNED_OUT) !== null) ?? false,
  set: () => ignoreBlocked(() => sessionStorage.setItem(SIGNED_OUT, '1')),
  clear: () => ignoreBlocked(() => sessionStorage.removeItem(SIGNED_OUT)),
}

/** Trình duyệt chặn dữ liệu trang thì mọi thao tác với sessionStorage đều ném lỗi: chỉ mất phần ghi nhớ này. */
function ignoreBlocked<T>(run: () => T): T | undefined {
  try {
    return run()
  } catch {
    return undefined
  }
}

/** Tải lại trang: lấy lại access token bằng cookie. Chỉ 401 mới là chưa đăng nhập. */
const restore = () =>
  refreshAccessToken()
    .then(loadUser)
    .then((session) => {
      signedOut.clear()
      return session
    })
    .catch((error: unknown): Session =>
      isAxiosError(error) && error.response?.status === 401
        ? { status: 'anonymous', reason: signedOut.get() ? 'signedOut' : undefined }
        : { status: 'error', message: errorMessage(error) },
    )

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session>({ status: 'loading' })

  useEffect(() => {
    // Yêu cầu cũ có thể trả 401 sau khi đã đăng xuất: giữ nguyên lý do
    onSessionExpired(() =>
      setSession((s) => (s.status === 'anonymous' ? s : { status: 'anonymous', reason: 'expired' })),
    )
    void restore().then(setSession)
  }, [])

  const retry = useCallback(() => {
    setSession({ status: 'loading' })
    void restore().then(setSession)
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    const { data } = await api.post<{ accessToken: string }>('/auth/login', { email, password })
    setAccessToken(data.accessToken)
    signedOut.clear()
    setSession(await loadUser())
  }, [])

  const logout = useCallback(async () => {
    // Chưa thu hồi được refresh token thì không báo đã đăng xuất: tải lại trang sẽ vào lại phiên cũ
    await api.post('/auth/logout').catch((error: unknown) => {
      if (!isAxiosError(error) || error.response?.status !== 401) throw error
    })
    signedOut.set()
    forgetChats()
    setAccessToken(null)
    setSession({ status: 'anonymous', reason: 'signedOut' })
  }, [])

  const updateUser = useCallback((changes: Partial<User>) => {
    setSession((s) => (s.status === 'signedIn' ? { status: 'signedIn', user: { ...s.user, ...changes } } : s))
  }, [])

  return <AuthContext value={{ session, retry, login, logout, updateUser }}>{children}</AuthContext>
}
