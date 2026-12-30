import { ChevronDown, HardDrive, KeyRound, LogOut, UserRound } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import type { User } from '../auth/context'
import { msg, useT } from '../i18n/i18n'
import { Avatar } from './Avatar'

/** Phần sau dấu # là id của từng phần trong trang Cài đặt. */
const ITEMS = [
  ['/settings#profile', msg('Hồ sơ'), UserRound],
  ['/settings#usage', msg('Dung lượng và lượt AI'), HardDrive],
  ['/settings#password', msg('Đổi mật khẩu'), KeyRound],
] as const

const item = 'flex w-full cursor-pointer items-center gap-3 rounded-lg px-3 py-2.5 text-slate-700 hover:bg-slate-50'

/** Bấm vào tên người dùng trên header: các mục cài đặt và đăng xuất. */
export function UserMenu({ user, onSignOut }: { user: User; onSignOut: () => void }) {
  const t = useT()
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!open) return
    const escape = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      setOpen(false)
      button.current?.focus()
    }
    const outside = (event: Event) => !box.current?.contains(event.target as Node) && setOpen(false)
    window.addEventListener('keydown', escape)
    window.addEventListener('pointerdown', outside)
    window.addEventListener('focusin', outside)
    return () => {
      window.removeEventListener('keydown', escape)
      window.removeEventListener('pointerdown', outside)
      window.removeEventListener('focusin', outside)
    }
  }, [open])

  return (
    <div ref={box} className="relative shrink-0">
      <button
        ref={button}
        type="button"
        aria-label={`${t('Tài khoản')}: ${user.fullName}`}
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        className="flex cursor-pointer items-center gap-2 rounded-full p-0.5 font-medium hover:bg-slate-50 sm:pl-3"
      >
        <span className="hidden max-w-48 truncate sm:block">{user.fullName}</span>
        <Avatar user={user} />
        <ChevronDown className="hidden size-4 text-slate-400 sm:block" aria-hidden />
      </button>
      {open && (
        <nav
          aria-label={t('Tài khoản')}
          className="absolute right-0 z-20 mt-2 w-64 max-w-[calc(100vw-2rem)] rounded-lg border border-slate-200 bg-surface p-2 shadow-lg"
        >
          <div className="mb-1 border-b border-slate-200 px-3 pt-1 pb-2">
            <p className="truncate font-semibold sm:hidden">{user.fullName}</p>
            <p className="truncate text-sm text-slate-600">{user.email}</p>
          </div>
          <ul>
            {ITEMS.map(([to, label, Icon]) => (
              <li key={to}>
                <Link to={to} onClick={() => setOpen(false)} className={item}>
                  <Icon className="size-4.5" aria-hidden />
                  {t(label)}
                </Link>
              </li>
            ))}
          </ul>
          <div className="mt-1 border-t border-slate-200 pt-1">
            <button
              type="button"
              onClick={() => {
                setOpen(false)
                onSignOut()
              }}
              className={item}
            >
              <LogOut className="size-4.5" aria-hidden />
              {t('Đăng xuất')}
            </button>
          </div>
        </nav>
      )}
    </div>
  )
}
