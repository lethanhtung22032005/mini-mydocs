import { CircleAlert, Inbox, LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { useT } from '../i18n/i18n'

/** Ba trạng thái dùng chung cho mọi màn hình (FR-UI-04). */
export function Loading({ label }: { label?: string }) {
  const t = useT()
  return (
    <div role="status" className="flex flex-col items-center gap-3 p-12 text-slate-500">
      <LoaderCircle className="size-8 animate-spin text-link" aria-hidden />
      {label ?? t('Đang tải…')}
    </div>
  )
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-3 p-12 text-center text-slate-500">
      <Inbox className="size-10" aria-hidden />
      <p className="font-medium text-slate-700">{title}</p>
      {children}
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry: () => void }) {
  const t = useT()
  return (
    <div className="flex flex-col items-center gap-3 p-12 text-center">
      <CircleAlert className="size-10 text-red-600" aria-hidden />
      <p className="text-slate-700">{message}</p>
      <button type="button" onClick={onRetry} className="btn-primary">
        {t('Thử lại')}
      </button>
    </div>
  )
}
