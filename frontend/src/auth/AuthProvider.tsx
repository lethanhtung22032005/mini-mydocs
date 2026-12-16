import { isAxiosError } from 'axios'
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { api, onSessionExpired, refreshAccessToken, setAccessToken } from '../api/client'
import { errorMessage } from '../api/errors'
import { AuthContext, type Session, type User } from './context'

const loadUser = async (): Promise<Session> => ({ status: 'signedIn', user: (await api.get<User>('/auth/me')).data })

/** Tải lại trang: lấy lại access token bằng cookie. Chỉ 401 mới là chưa đăng nhập. */
const restore = () =>
  refreshAccessToken()
    .then(loadUser)
    .catch((error: unknown): Session =>
      isAxiosError(error) && error.response?.status === 401
        ? { status: 'anonymous' }
        : { status: 'error', message: errorMessage(error) },
    )

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session>({ status: 'loading' })

  useEffect(() => {
    onSessionExpired(() => setSession({ status: 'anonymous', reason: 'expired' }))
    void restore().then(setSession)
  }, [])

  const retry = useCallback(() => {
    setSession({ status: 'loading' })
    void restore().then(setSession)
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    const { data } = await api.post<{ accessToken: string }>('/auth/login', { email, password })
    setAccessToken(data.accessToken)
    setSession(await loadUser())
  }, [])

  const logout = useCallback(async () => {
    // Chưa thu hồi được refresh token thì không báo đã đăng xuất: tải lại trang sẽ vào lại phiên cũ
    await api.post('/auth/logout').catch((error: unknown) => {
      if (!isAxiosError(error) || error.response?.status !== 401) throw error
    })
    setAccessToken(null)
    setSession({ status: 'anonymous', reason: 'signedOut' })
  }, [])

  const updateUser = useCallback((changes: Partial<User>) => {
    setSession((s) => (s.status === 'signedIn' ? { status: 'signedIn', user: { ...s.user, ...changes } } : s))
  }, [])

  return <AuthContext value={{ session, retry, login, logout, updateUser }}>{children}</AuthContext>
}
