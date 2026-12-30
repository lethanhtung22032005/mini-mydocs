import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import { detailMessage, errorMessage } from '../api/errors'
import type { Chat } from './chatTypes'
import type { Doc } from './types'
import { useT } from '../i18n/i18n'

type Category = { id: number; name: string }
type Mode = 'one' | 'many' | 'library'

const MAX_DOCUMENTS = 20
const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-surface px-3 py-2.5'

/** Chọn phạm vi cho phiên mới: một tài liệu, nhiều tài liệu, một danh mục hoặc toàn bộ thư viện (FR-CHAT-10, FR-CHAT-11, FR-CHAT-14). */
export function NewChat({
  documents,
  readyTotal = documents.length,
  onCreated,
}: {
  documents: Doc[]
  /** Tổng số tài liệu sẵn sàng; `documents` chỉ là trang đầu (tối đa 100). */
  readyTotal?: number
  onCreated: (sessionId: number) => void
}) {
  const t = useT()
  const [mode, setMode] = useState<Mode>('one')
  const [documentId, setDocumentId] = useState('')
  const [byCategory, setByCategory] = useState(false)
  const [picked, setPicked] = useState<number[]>([])
  const [categories, setCategories] = useState<Category[]>([])
  const [category, setCategory] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (mode !== 'many') return
    let current = true
    api.get<{ items: Category[] }>('/categories').then(
      ({ data }) => current && setCategories(data.items),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [mode])

  const ready =
    mode === 'library'
      ? true
      : mode === 'one'
        ? Boolean(documentId)
        : byCategory
          ? Boolean(category)
          : picked.length > 0 && picked.length <= MAX_DOCUMENTS

  async function start(event: FormEvent) {
    event.preventDefault()
    if (!ready || busy) return
    setBusy(true)
    setError('')
    try {
      const body =
        mode === 'library' ? { library: true } : byCategory ? { categoryId: Number(category) } : { documentIds: picked }
      const { data } =
        mode === 'one'
          ? await api.post<Chat>(`/documents/${documentId}/chat/sessions`)
          : await api.post<Chat>('/chat/sessions', body)
      onCreated(data.sessionId)
    } catch (e) {
      setError(detailMessage(e, 'documentIds'))
      setBusy(false)
    }
  }

  return (
    <form onSubmit={start} className="mx-auto w-full max-w-xl space-y-5 p-4 text-sm lg:p-8">
      <div>
        <h2 className="text-lg font-semibold">{t('Cuộc trò chuyện mới')}</h2>
        <p className="mt-1 text-slate-500">{t('Chọn phạm vi tài liệu mà AI được dùng để trả lời.')}</p>
      </div>
      <div role="group" aria-label={t('Phạm vi hỏi')} className="grid grid-cols-3 gap-1 rounded-lg bg-slate-100 p-1">
        {(
          [
            ['one', t('Một tài liệu')],
            ['many', t('Nhiều tài liệu')],
            ['library', t('Toàn bộ thư viện')],
          ] as const
        ).map(([value, name]) => (
          <button
            key={value}
            type="button"
            aria-pressed={mode === value}
            onClick={() => {
              setMode(value)
              setError('')
            }}
            className={`cursor-pointer rounded-md px-3 py-2 font-medium ${
              mode === value ? 'bg-surface text-link shadow-sm' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            {name}
          </button>
        ))}
      </div>
      {mode === 'library' ? (
        <p className="rounded-lg border border-indigo-100 bg-indigo-50 p-3 text-slate-700">
          {t(
            'AI tìm câu trả lời trong mọi tài liệu sẵn sàng của bạn ({n} tài liệu), kể cả tài liệu tải lên sau khi tạo phiên. Mỗi nguồn ghi rõ tên tài liệu và trang.',
            { n: readyTotal },
          )}
        </p>
      ) : mode === 'one' ? (
        <label className="block font-medium">
          {t('Tài liệu')}
          <select value={documentId} onChange={(e) => setDocumentId(e.target.value)} className={field}>
            <option value="" disabled>
              {t('Chọn tài liệu để hỏi')}
            </option>
            {documents.map((d) => (
              <option key={d.id} value={d.id}>
                {d.title}
              </option>
            ))}
          </select>
        </label>
      ) : (
        <>
          <div className="flex gap-4">
            {[
              [t('Chọn tài liệu'), false],
              [t('Theo danh mục'), true],
            ].map(([name, value]) => (
              <label key={String(name)} className="flex items-center gap-1.5">
                <input type="radio" checked={byCategory === value} onChange={() => setByCategory(Boolean(value))} />
                {name}
              </label>
            ))}
          </div>
          {byCategory ? (
            <label className="block font-medium">
              {t('Danh mục')}
              <select value={category} onChange={(e) => setCategory(e.target.value)} className={field}>
                <option value="">{t('Chọn danh mục')}</option>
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
                {t('Tài liệu')} ({picked.length}/{MAX_DOCUMENTS})
              </legend>
              <div className="mt-1 max-h-60 space-y-1 overflow-y-auto rounded-lg border border-slate-200 p-2">
                {documents.map((d) => (
                  <label key={d.id} className="flex items-center gap-2 rounded px-1 py-1 hover:bg-slate-50">
                    <input
                      type="checkbox"
                      checked={picked.includes(d.id)}
                      disabled={picked.length >= MAX_DOCUMENTS && !picked.includes(d.id)}
                      onChange={(e) =>
                        setPicked((list) => (e.target.checked ? [...list, d.id] : list.filter((x) => x !== d.id)))
                      }
                    />
                    <span className="min-w-0 break-words">{d.title}</span>
                  </label>
                ))}
              </div>
            </fieldset>
          )}
        </>
      )}
      {error && <p className="notice-error">{error}</p>}
      <button type="submit" className="btn-primary w-full" disabled={!ready || busy}>
        {t('Bắt đầu hỏi')}
      </button>
    </form>
  )
}
