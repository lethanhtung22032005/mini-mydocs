import { MessageSquarePlus, Pencil, Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import type { Chat } from './chatTypes'
import { useT } from '../i18n/i18n'

type Session = { sessionId: number; title: string | null }
type Props = {
  documentId: number
  sessionId: number
  /** Đổi khi có tin nhắn mới, để đọc lại tên và thứ tự. */
  messageCount: number
  disabled: boolean
  /** Đang chuyển, tạo hoặc xóa phiên: khung chat không được gửi vào phiên sắp rời đi. */
  onBusy: (busy: boolean) => void
  onOpen: (chat: Chat) => void
  onRemoved: () => void
}

const icon = 'cursor-pointer rounded-lg border border-slate-300 p-2 disabled:cursor-default disabled:opacity-50'

/** Chọn, tạo, đổi tên, xóa phiên chat của một tài liệu (FR-CHAT-10). */
export function SessionBar({ documentId, sessionId, messageCount, disabled, onBusy, onOpen, onRemoved }: Props) {
  const t = useT()
  const [sessions, setSessions] = useState<Session[]>([])
  const [version, setVersion] = useState(0)
  const [action, setAction] = useState<'rename' | 'delete'>()
  const [title, setTitle] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    let current = true
    api.get<Session[]>('/chat/sessions', { params: { documentId } }).then(
      ({ data }) => current && Array.isArray(data) && setSessions(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [documentId, sessionId, messageCount, version])

  async function run(work: () => Promise<void>) {
    setError('')
    setBusy(true)
    onBusy(true)
    try {
      await work()
      setVersion((v) => v + 1)
    } catch (e) {
      setError(errorMessage(e))
    }
    setBusy(false)
    onBusy(false)
    setAction(undefined)
  }

  const open = (request: Promise<{ data: Chat }>) => run(async () => onOpen((await request).data))
  const selected = sessions.find((s) => s.sessionId === sessionId)
  const locked = disabled || busy

  return (
    <div className="space-y-2">
      <div className="flex items-center gap-2">
        <select
          aria-label={t('Phiên chat')}
          value={sessionId}
          disabled={locked}
          onChange={(e) => void open(api.get<Chat>(`/chat/sessions/${e.target.value}`))}
          className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-surface px-2 py-2"
        >
          {!selected && <option value={sessionId}>{t('Phiên mới')}</option>}
          {sessions.map((s) => (
            <option key={s.sessionId} value={s.sessionId}>
              {s.title ?? t('Phiên mới')}
            </option>
          ))}
        </select>
        <button
          type="button"
          aria-label={t('Chat mới')}
          title={t('Chat mới')}
          className={icon}
          disabled={locked}
          onClick={() => void open(api.post<Chat>(`/documents/${documentId}/chat/sessions`))}
        >
          <MessageSquarePlus className="size-4" aria-hidden />
        </button>
        <button
          type="button"
          aria-label={t('Đổi tên phiên')}
          title={t('Đổi tên phiên')}
          className={icon}
          disabled={locked}
          onClick={() => {
            setTitle(selected?.title ?? '')
            setAction('rename')
          }}
        >
          <Pencil className="size-4" aria-hidden />
        </button>
        <button
          type="button"
          aria-label={t('Xóa phiên')}
          title={t('Xóa phiên')}
          className={icon}
          disabled={locked}
          onClick={() => setAction('delete')}
        >
          <Trash2 className="size-4" aria-hidden />
        </button>
      </div>
      {error && <p className="notice-error">{error}</p>}
      {action === 'rename' && (
        <Dialog
          title={t('Đổi tên phiên')}
          confirmLabel={t('Lưu')}
          onClose={() => setAction(undefined)}
          onConfirm={() => run(async () => void (await api.patch(`/chat/sessions/${sessionId}`, { title })))}
        >
          <Field
            label={t('Tên phiên')}
            value={title}
            maxLength={100}
            required
            onChange={(e) => setTitle(e.target.value)}
          />
        </Dialog>
      )}
      {action === 'delete' && (
        <Dialog
          title={t('Xóa phiên chat?')}
          confirmLabel={t('Xóa')}
          onClose={() => setAction(undefined)}
          onConfirm={() =>
            run(async () => {
              await api.delete(`/chat/sessions/${sessionId}`)
              onRemoved()
            })
          }
        >
          <p>{t('Câu hỏi, câu trả lời và nguồn của phiên này sẽ bị xóa, không khôi phục được.')}</p>
        </Dialog>
      )}
    </div>
  )
}
