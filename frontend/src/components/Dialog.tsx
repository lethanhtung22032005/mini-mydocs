import { useEffect, useState, type FormEvent, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from 'react'
import { useT } from '../i18n/i18n'

type Props = {
  title: string
  confirmLabel: string
  onConfirm: () => Promise<void>
  onClose: () => void
  children: ReactNode
}

/** Tab không được đi ra nền phía sau hộp thoại. */
function keepFocusInside(event: ReactKeyboardEvent<HTMLFormElement>) {
  if (event.key !== 'Tab') return
  const items = event.currentTarget.querySelectorAll<HTMLElement>('button:not(:disabled), input, select, textarea')
  const edge = items[event.shiftKey ? 0 : items.length - 1]
  if (document.activeElement === edge) {
    event.preventDefault()
    items[event.shiftKey ? items.length - 1 : 0].focus()
  }
}

export function Dialog({ title, confirmLabel, onConfirm, onClose, children }: Props) {
  const t = useT()
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    const close = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', close)
    return () => window.removeEventListener('keydown', close)
  }, [onClose])

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    await onConfirm()
    setBusy(false)
  }

  return (
    <div className="fixed inset-0 z-40 grid place-items-center bg-black/50 p-4">
      <form
        onKeyDown={keepFocusInside}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onSubmit={submit}
        className="w-full max-w-md space-y-4 rounded-lg bg-surface p-6 shadow-xl"
      >
        <h2 className="text-lg font-bold">{title}</h2>
        {children}
        <div className="flex justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="cursor-pointer rounded-lg border border-slate-300 px-4 py-2"
          >
            {t('Hủy')}
          </button>
          <button type="submit" disabled={busy} autoFocus className="btn-primary">
            {confirmLabel}
          </button>
        </div>
      </form>
    </div>
  )
}
