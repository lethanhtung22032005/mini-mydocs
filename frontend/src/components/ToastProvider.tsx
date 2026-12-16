import { useCallback, useRef, useState, type ReactNode } from 'react'
import { ToastContext, type Toast } from './toast'

const DURATION = 5000

/** Thông báo thành công/thất bại (FR-UI-05). */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<{ id: number; message: string; kind: 'ok' | 'error' }[]>([])
  const next = useRef(0)
  const toast = useCallback<Toast>((message, kind = 'ok') => {
    const id = next.current++
    setToasts((list) => [...list, { id, message, kind }])
    setTimeout(() => setToasts((list) => list.filter((t) => t.id !== id)), DURATION)
  }, [])
  return (
    <ToastContext value={toast}>
      {children}
      <div aria-live="polite" className="fixed right-4 bottom-4 z-50 w-72 max-w-[calc(100vw-2rem)] space-y-2">
        {toasts.map((t) => (
          <p key={t.id} className={`shadow-lg ${t.kind === 'ok' ? 'notice-ok' : 'notice-error'}`}>
            {t.message}
          </p>
        ))}
      </div>
    </ToastContext>
  )
}
