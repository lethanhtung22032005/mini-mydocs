import { Trash2 } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { ChatPanel } from './ChatPanel'
import type { Chat } from './chatTypes'
import type { Doc } from './types'

type Session = { sessionId: number; scope: string; scopeName: string | null; title: string | null }
type Category = { id: number; name: string }

const MAX_DOCUMENTS = 20

/** Hỏi trên nhiều tài liệu hoặc một danh mục (FR-CHAT-11). */
export function ScopedChat({ documents }: { documents: Doc[] }) {
  const [params, setParams] = useSearchParams()
  const [sessions, setSessions] = useState<Session[]>()
  const [categories, setCategories] = useState<Category[]>([])
  const [version, setVersion] = useState(0)
  const [byCategory, setByCategory] = useState(false)
  const [picked, setPicked] = useState<number[]>([])
  const [category, setCategory] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [deleting, setDeleting] = useState(false)

  const id = Number(params.get('session'))
  const selected = sessions?.find((s) => s.sessionId === id)
  const open = (session?: number) =>
    setParams(session ? { mode: 'many', session: String(session) } : { mode: 'many' }, { replace: true })

  useEffect(() => {
    let current = true
    api.get<Session[]>('/chat/sessions').then(
      ({ data }) => current && setSessions(data.filter((s) => s.scope !== 'DOCUMENT')),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  useEffect(() => {
    let current = true
    api.get<{ items: Category[] }>('/categories').then(
      ({ data }) => current && setCategories(data.items),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [])

  const ready = byCategory ? Boolean(category) : picked.length > 0 && picked.length <= MAX_DOCUMENTS

  async function start(event: FormEvent) {
    event.preventDefault()
    if (!ready || busy) return
    setBusy(true)
    setError('')
    try {
      const body = byCategory ? { categoryId: Number(category) } : { documentIds: picked }
      const { data } = await api.post<Chat>('/chat/sessions', body)
      open(data.sessionId)
      setVersion((v) => v + 1)
    } catch (e) {
      setError(apiError(e).details?.documentIds ?? errorMessage(e))
    }
    setBusy(false)
  }

  async function remove() {
    try {
      await api.delete(`/chat/sessions/${id}`)
      setSessions((list) => list?.filter((s) => s.sessionId !== id))
      open()
    } catch (e) {
      setError(errorMessage(e))
    }
    setDeleting(false)
  }

  return (
    <div className="space-y-4">
      <div className="flex items-end gap-2">
        <label className="min-w-0 flex-1 text-sm font-medium">
          Phiên đã có
          <select
            value={selected ? id : ''}
            onChange={(e) => open(Number(e.target.value))}
            className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5"
          >
            <option value="">Phiên mới…</option>
            {sessions?.map((s) => (
              <option key={s.sessionId} value={s.sessionId}>
                {s.title ?? s.scopeName}
              </option>
            ))}
          </select>
        </label>
        {selected && (
          <button
            type="button"
            aria-label="Xóa phiên"
            title="Xóa phiên"
            className="cursor-pointer rounded-lg border border-slate-300 p-3"
            onClick={() => setDeleting(true)}
          >
            <Trash2 className="size-4" aria-hidden />
          </button>
        )}
      </div>
      {error && <p className="notice-error">{error}</p>}
      {selected ? (
        <section className="rounded-lg border border-slate-200 bg-white p-4">
          <p className="mb-2 text-sm text-slate-500">{selected.scopeName}</p>
          <ChatPanel key={id} sessionId={id} />
        </section>
      ) : (
        <form onSubmit={start} className="space-y-3 rounded-lg border border-slate-200 bg-white p-4 text-sm">
          <div className="flex gap-4">
            {[
              ['Chọn tài liệu', false],
              ['Theo danh mục', true],
            ].map(([name, value]) => (
              <label key={String(name)} className="flex items-center gap-1.5">
                <input type="radio" checked={byCategory === value} onChange={() => setByCategory(Boolean(value))} />
                {name}
              </label>
            ))}
          </div>
          {byCategory ? (
            <label className="block font-medium">
              Danh mục
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5"
              >
                <option value="">Chọn danh mục</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </label>
          ) : (
            <fieldset>
              <legend className="font-medium">
                Tài liệu ({picked.length}/{MAX_DOCUMENTS})
              </legend>
              <div className="mt-1 max-h-60 space-y-1 overflow-y-auto">
                {documents.map((d) => (
                  <label key={d.id} className="flex items-center gap-2">
                    <input
                      type="checkbox"
                      checked={picked.includes(d.id)}
                      disabled={picked.length >= MAX_DOCUMENTS && !picked.includes(d.id)}
                      onChange={(e) =>
                        setPicked((list) => (e.target.checked ? [...list, d.id] : list.filter((x) => x !== d.id)))
                      }
                    />
                    {d.title}
                  </label>
                ))}
              </div>
            </fieldset>
          )}
          <button type="submit" className="btn-primary" disabled={!ready || busy}>
            Bắt đầu hỏi
          </button>
        </form>
      )}
      {deleting && (
        <Dialog title="Xóa phiên chat?" confirmLabel="Xóa" onClose={() => setDeleting(false)} onConfirm={remove}>
          <p>Câu hỏi, câu trả lời và nguồn của phiên này sẽ bị xóa, không khôi phục được.</p>
        </Dialog>
      )}
    </div>
  )
}
