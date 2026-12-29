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
import { LanguageSwitch } from '../i18n/LanguageSwitch'
import { ThemeSwitch } from '../theme/ThemeSwitch'
import { useTitle } from './useTitle'
import { HeaderSearch } from '../search/HeaderSearch'
import { UploadProvider } from '../documents/UploadProvider'
import { msg, useT } from '../i18n/i18n'

export const NAV = [
  { to: '/', label: msg('Dashboard'), icon: LayoutDashboard, tone: 'bg-indigo-50 text-link' },
  { to: '/documents', label: msg('Tài liệu của tôi'), icon: FileText, tone: 'bg-docs-soft text-docs' },
  { to: '/chat', label: msg('AI Chat'), icon: MessageSquare, tone: 'bg-chat-soft text-chat' },
  { to: '/wiki', label: msg('Wiki'), icon: BookOpenText, tone: 'bg-wiki-soft text-wiki' },
  { to: '/categories', label: msg('Danh mục'), icon: Folder, tone: 'bg-cats-soft text-cats' },
  { to: '/settings', label: msg('Cài đặt'), icon: Settings, tone: 'bg-slate-100 text-slate-700' },
]

const item = 'flex w-full items-center gap-3 rounded-lg px-2 py-1.5'

export function Layout() {
  const t = useT()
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
  const page = NAV.find((n) => n.to === pathname)
  useTitle(page && t(page.label))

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
          aria-label={t('Menu chính')}
          className={`${open ? 'flex' : 'hidden'} fixed inset-y-0 left-0 z-20 w-64 flex-col border-r border-slate-200 bg-surface p-3 lg:sticky lg:top-0 lg:flex lg:h-screen`}
        >
          <p className="flex items-center gap-3 p-3 pl-12 text-xl font-bold text-link lg:pl-3">
            <BookOpen aria-hidden /> Mini MyDocs
          </p>
          <ul className="mt-2 flex-1 space-y-1">
            {NAV.map(({ to, label, icon: Icon, tone }) => (
              <li key={to}>
                <NavLink
                  to={to}
                  end={to === '/'}
                  onClick={() => setOpen(false)}
                  className={({ isActive }) =>
                    `${item} ${isActive ? `${tone} font-semibold` : 'text-slate-600 hover:bg-slate-50'}`
                  }
                >
                  <span className={`grid size-8 shrink-0 place-items-center rounded-lg ${tone}`}>
                    <Icon className="size-4.5" aria-hidden />
                  </span>
                  {t(label)}
                </NavLink>
              </li>
            ))}
          </ul>
          <div className="mb-2 ml-2 flex flex-wrap gap-2 lg:hidden">
            <LanguageSwitch />
            <ThemeSwitch />
          </div>
          <button type="button" onClick={signOut} className={`${item} text-slate-600 hover:bg-slate-50`}>
            <span className="grid size-8 place-items-center">
              <LogOut className="size-4.5" aria-hidden />
            </span>
            {t('Đăng xuất')}
          </button>
        </nav>
        {open && (
          <div aria-hidden className="fixed inset-0 z-10 bg-black/50 lg:hidden" onClick={() => setOpen(false)} />
        )}
        <div className="min-w-0 flex-1">
          <header className="flex items-center justify-between gap-3 border-b border-slate-200 bg-surface px-4 py-3">
            <button
              type="button"
              aria-label={open ? t('Đóng menu') : t('Mở menu')}
              aria-expanded={open}
              onClick={() => setOpen(!open)}
              className="z-30 p-1 lg:invisible"
            >
              {open ? <X /> : <Menu />}
            </button>
            <HeaderSearch />
            <LanguageSwitch className="hidden lg:flex" />
            <ThemeSwitch className="hidden lg:flex" />
            <p className="flex min-w-0 shrink-0 items-center gap-3 font-medium">
              <span className="hidden max-w-48 truncate sm:block">{name}</span>
              {session.status === 'signedIn' && <Avatar user={session.user} />}
            </p>
          </header>
          <main className="p-4 lg:p-8">
            {logoutFailed && (
              <p role="alert" className="notice-error">
                {t('Chưa đăng xuất được, vui lòng kiểm tra kết nối rồi thử lại.')}
              </p>
            )}
            <Outlet />
          </main>
        </div>
      </div>
    </UploadProvider>
  )
}
