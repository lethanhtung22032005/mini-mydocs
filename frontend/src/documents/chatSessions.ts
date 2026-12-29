import { locale, translate } from '../i18n/i18n'
import { serverText } from '../i18n/serverText'
export type SessionInfo = {
  sessionId: number
  scope: 'DOCUMENT' | 'MULTI' | 'CATEGORY' | 'LIBRARY'
  documentId: number | null
  /** Mô tả phạm vi nhiều tài liệu/danh mục; null với phiên một tài liệu. */
  scopeName: string | null
  title: string | null
  updatedAt: string
}

const sameDay = (a: Date, b: Date) => a.toDateString() === b.toDateString()

/** Chia phiên (đã xếp mới nhất trước) thành "Hôm nay" và "Trước đó". */
export function groupByDay(sessions: SessionInfo[], now = new Date()) {
  const today = sessions.filter((s) => sameDay(new Date(s.updatedAt), now))
  const earlier = sessions.filter((s) => !sameDay(new Date(s.updatedAt), now))
  return [
    [translate('Hôm nay'), today],
    [translate('Trước đó'), earlier],
  ].filter(([, list]) => list.length > 0) as [string, SessionInfo[]][]
}

/** Hôm nay: giờ; hôm khác: ngày. */
export function shortTime(iso: string, now = new Date()) {
  const date = new Date(iso)
  return sameDay(date, now)
    ? date.toLocaleTimeString(locale(), { hour: '2-digit', minute: '2-digit' })
    : date.toLocaleDateString(locale(), { day: '2-digit', month: '2-digit' })
}

/** Tên phạm vi để hiện trên chip: phiên một tài liệu lấy tên tài liệu. */
export function scopeLabel(session: SessionInfo, titles: Map<number, string>) {
  if (session.scope !== 'DOCUMENT')
    return session.scopeName ? serverText(session.scopeName) : translate('Nhiều tài liệu')
  return (session.documentId !== null && titles.get(session.documentId)) || translate('Một tài liệu')
}
