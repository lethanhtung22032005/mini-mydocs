import { createContext, useContext } from 'react'

export type User = { id: number; email: string; fullName: string; hasAvatar: boolean }

export type Session =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'anonymous'; reason?: 'expired' | 'signedOut' }
  | { status: 'signedIn'; user: User }

export type Auth = {
  session: Session
  retry: () => void
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export const useAuth = () => useContext(AuthContext)!
