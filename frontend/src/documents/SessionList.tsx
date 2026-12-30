import { FileText, Library, Plus } from 'lucide-react'
import { groupByDay, scopeLabel, shortTime, type SessionInfo } from './chatSessions'
import { useT } from '../i18n/i18n'

type Props = {
  sessions: SessionInfo[]
  titles: Map<number, string>
  selected?: number
  onSelect: (sessionId: number) => void
  onNew: () => void
}

/** Cột trái trang AI Chat: nút tạo phiên và mọi phiên của người dùng (FR-CHAT-10). */
export function SessionList({ sessions, titles, selected, onSelect, onNew }: Props) {
  const t = useT()
  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className="border-b border-slate-200 p-3">
        <button type="button" className="btn-primary w-full gap-2" onClick={onNew}>
          <Plus className="size-4" aria-hidden />
          {t('Cuộc trò chuyện mới')}
        </button>
      </div>
      <nav aria-label={t('Phiên chat')} className="min-h-0 flex-1 space-y-4 overflow-y-auto p-3">
        {sessions.length === 0 && (
          <p className="px-2 py-6 text-center text-sm text-slate-500">{t('Chưa có phiên nào.')}</p>
        )}
        {groupByDay(sessions).map(([group, list]) => (
          <section key={group}>
            <h2 className="mb-1 px-2 text-xs font-semibold tracking-wide text-slate-500 uppercase">{group}</h2>
            <ul className="space-y-1">
              {list.map((s) => {
                const active = s.sessionId === selected
                const Icon = s.scope === 'DOCUMENT' ? FileText : Library
                return (
                  <li key={s.sessionId}>
                    <button
                      type="button"
                      aria-current={active ? 'true' : undefined}
                      onClick={() => onSelect(s.sessionId)}
                      className={`w-full cursor-pointer rounded-lg border px-3 py-2.5 text-left ${
                        active ? 'border-indigo-200 bg-indigo-50' : 'border-transparent hover:bg-slate-50'
                      }`}
                    >
                      <span className={`block truncate text-sm font-medium ${active ? 'text-link' : ''}`}>
                        {s.title ?? t('Phiên mới')}
                      </span>
                      <span className="mt-1.5 flex items-center gap-2 text-xs text-slate-500">
                        <span className="inline-flex min-w-0 items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5">
                          <Icon className="size-3 shrink-0" aria-hidden />
                          <span className="truncate">{scopeLabel(s, titles)}</span>
                        </span>
                        <span className="ml-auto shrink-0">{shortTime(s.updatedAt)}</span>
                      </span>
                    </button>
                  </li>
                )
              })}
            </ul>
          </section>
        ))}
      </nav>
    </div>
  )
}
