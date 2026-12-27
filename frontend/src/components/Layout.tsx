import {
  BookOpen,
  BookOpenText,
  FileText,
  Folder,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquare,
  Settings,
  X,
} from 'lucide-react'
import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { useAuth } from '../auth/context'
import { Avatar } from './Avatar'
import { useTitle } from './useTitle'
import { HeaderSearch } from '../search/HeaderSearch'
import { UploadProvider } from '../documents/UploadProvider'

export const NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/documents', label: 'Tài liệu của tôi', icon: FileText },
  { to: '/chat', label: 'AI Chat', icon: MessageSquare },
  { to: '/wiki', label: 'Wiki', icon: BookOpenText },
  { to: '/categories', label: 'Danh mục', icon: Folder },
  { to: '/settings', label: 'Cài đặt', icon: Settings },
]

const item = 'flex w-full items-center gap-3 rounded-lg px-3 py-2.5'

export function Layout() {
  const { session, logout } = useAuth()
  const [open, setOpen] = useState(false)
  const [logoutFailed, setLogoutFailed] = useState(false)
  const signOut = () => {
    setLogoutFailed(false)
    logout().catch(() => {
      setOpen(false)
      setLogoutFailed(true)
    })
  }
  const { pathname } = useLocation()
  useTitle(NAV.find((n) => n.to === pathname)?.label)

  useEffect(() => {
    if (!open) return
    const close = (event: KeyboardEvent) => event.key === 'Escape' && setOpen(false)
    window.addEventListener('keydown', close)
    return () => window.removeEventListener('keydown', close)
  }, [open])

  const name = session.status === 'signedIn' ? session.user.fullName : ''
  return (
    <UploadProvider>
      <div className="min-h-screen lg:flex">
        {/* Màn hình nhỏ: sidebar thu thành menu (US-28.2) */}
        <nav
          aria-label="Menu chính"
          className={`${open ? 'flex' : 'hidden'} fixed inset-y-0 left-0 z-20 w-64 flex-col border-r border-slate-200 bg-white p-3 lg:sticky lg:top-0 lg:flex lg:h-screen`}
        >
          <p className="flex items-center gap-3 p-3 pl-12 text-xl font-bold text-primary lg:pl-3">
            <BookOpen aria-hidden /> Mini MyDocs
          </p>
          <ul className="mt-2 flex-1 space-y-1">
            {NAV.map(({ to, label, icon: Icon }) => (
              <li key={to}>
                <NavLink
                  to={to}
                  end={to === '/'}
                  onClick={() => setOpen(false)}
                  className={({ isActive }) =>
                    `${item} ${isActive ? 'bg-indigo-50 font-semibold text-primary' : 'text-slate-600 hover:bg-slate-50'}`
                  }
                >
                  <Icon className="size-5" aria-hidden />
                  {label}
                </NavLink>
              </li>
            ))}
          </ul>
          <button type="button" onClick={signOut} className={`${item} text-slate-600 hover:bg-slate-50`}>
            <LogOut className="size-5" aria-hidden />
            Đăng xuất
          </button>
        </nav>
        {open && (
          <div aria-hidden className="fixed inset-0 z-10 bg-slate-900/40 lg:hidden" onClick={() => setOpen(false)} />
        )}
        <div className="min-w-0 flex-1">
          <header className="flex items-center justify-between gap-3 border-b border-slate-200 bg-white px-4 py-3">
            <button
              type="button"
              aria-label={open ? 'Đóng menu' : 'Mở menu'}
              aria-expanded={open}
              onClick={() => setOpen(!open)}
              className="z-30 p-1 lg:invisible"
            >
              {open ? <X /> : <Menu />}
            </button>
            <HeaderSearch />
            <p className="flex min-w-0 shrink-0 items-center gap-3 font-medium">
              <span className="truncate">{name}</span>
              {session.status === 'signedIn' && <Avatar user={session.user} />}
            </p>
          </header>
          <main className="p-4 lg:p-8">
            {logoutFailed && (
              <p role="alert" className="notice-error">
                Chưa đăng xuất được, vui lòng kiểm tra kết nối rồi thử lại.
              </p>
            )}
            <Outlet />
          </main>
        </div>
      </div>
    </UploadProvider>
  )
}
