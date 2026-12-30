import { Download, GraduationCap, Pencil, Plus, Sparkles, Trash2 } from 'lucide-react'
import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { detailMessage, errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import { ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { inFlight } from '../documents/inFlight'
import { locale, useT } from '../i18n/i18n'
import { addedMessage, saveText, toAnki, today, type Added, type Card } from './types'

type Action = { kind: 'generate' | 'create' } | { kind: 'edit' | 'delete'; card: Card }

const generating = inFlight<Added>()

/** Thẻ ôn tập của một tài liệu (FR-STU). */
export function CardsPanel({
  documentId,
  title,
  onPage,
}: {
  documentId: number
  title: string
  onPage: (page: number) => void
}) {
  const t = useT()
  const toast = useToast()
  const [cards, setCards] = useState<Card[]>()
  const [loadError, setLoadError] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(() => Boolean(generating.get(documentId)))
  const [version, setVersion] = useState(0)
  const [action, setAction] = useState<Action | null>(null)
  // yêu cầu về muộn chỉ được đóng đúng hộp thoại đã gửi nó, không đóng hộp thoại mở sau
  const close = useCallback(() => setAction((now) => (now === action ? null : now)), [action])
  const mounted = useRef(false)
  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
    }
  }, [])
  const url = `/documents/${documentId}/cards`

  useEffect(() => {
    let current = true
    api.get<Card[]>(url).then(
      ({ data }) => {
        if (!current) return
        setCards(data)
        setLoadError('')
      },
      (e: unknown) => current && setLoadError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [url, version])

  const follow = useCallback((request: Promise<Added>) => {
    let current = true
    request
      .then(
        () => current && setVersion((v) => v + 1),
        (e: unknown) => current && setError(detailMessage(e, 'pageFrom')),
      )
      .finally(() => current && setBusy(false))
    return () => {
      current = false
    }
  }, [])

  useEffect(() => {
    const running = generating.get(documentId)
    return running && follow(running)
  }, [documentId, follow, busy])

  function generate(range: object) {
    setError('')
    void generating
      .start(documentId, async () => (await api.post<Added>(`${url}/generate`, range)).data)
      .then(
        (added) => toast(addedMessage(added)),
        // còn ở đây thì follow báo ngay trong khung; đã sang mục khác thì vẫn phải cho biết
        (e: unknown) => !mounted.current && toast(detailMessage(e, 'pageFrom'), 'error'),
      )
    setBusy(true)
  }

  if (loadError) return <ErrorState message={loadError} onRetry={() => setVersion((v) => v + 1)} />
  if (!cards) return <Loading />

  const due = cards.filter((c) => c.dueOn <= today()).length
  const button = 'btn-secondary gap-1.5 px-3 py-1.5'
  const icon = 'cursor-pointer rounded p-1.5 hover:bg-slate-100'

  return (
    <div className="space-y-3 text-sm">
      {error && <p className="notice-error">{error}</p>}
      {busy && <Loading label={t('AI đang đặt câu hỏi, tài liệu dài có thể mất vài phút…')} />}
      {cards.length === 0 && !busy && (
        <p className="text-slate-500">
          {t(
            'Chưa có thẻ ôn tập. AI đặt câu hỏi từ tài liệu, bạn tự nhớ lại rồi lật thẻ; câu nào nhớ tốt sẽ được hỏi lại thưa dần.',
          )}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        {due > 0 && (
          <Link to={`/study?review=${documentId}`} className="btn-primary gap-1.5 px-3 py-1.5">
            <GraduationCap className="size-4" aria-hidden />
            {t('Ôn {n} thẻ', { n: due })}
          </Link>
        )}
        <button type="button" disabled={busy} className={button} onClick={() => setAction({ kind: 'generate' })}>
          <Sparkles className="size-4" aria-hidden />
          {t('Tạo thẻ bằng AI')}
        </button>
        <button type="button" className={button} onClick={() => setAction({ kind: 'create' })}>
          <Plus className="size-4" aria-hidden />
          {t('Tự thêm thẻ')}
        </button>
        {cards.length > 0 && (
          <button
            type="button"
            className={button}
            onClick={() => saveText(toAnki(cards), `${title.replace(/[\\/:*?"<>|]/g, '_').slice(0, 100)} - anki.txt`)}
          >
            <Download className="size-4" aria-hidden />
            {t('Xuất cho Anki')}
          </button>
        )}
      </div>
      {cards.length > 0 && (
        <ul className="divide-y divide-slate-200 border-t border-slate-200" aria-label={t('Thẻ ôn tập')}>
          {cards.map((card) => (
            <li key={card.id} className="flex items-start gap-2 py-3">
              <div className="min-w-0 flex-1 break-words">
                <details>
                  <summary className="cursor-pointer font-medium">{card.question}</summary>
                  <p className="mt-1 whitespace-pre-line">{card.answer}</p>
                </details>
                <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-500">
                  {card.page && (
                    <button
                      type="button"
                      onClick={() => onPage(card.page!)}
                      className="cursor-pointer rounded bg-indigo-50 px-1.5 font-medium text-link"
                    >
                      {t('Trang {page}', { page: card.page })}
                    </button>
                  )}
                  {card.dueOn <= today()
                    ? t('Cần ôn hôm nay')
                    : t('Ôn lại {date}', { date: new Date(`${card.dueOn}T00:00`).toLocaleDateString(locale()) })}
                </p>
              </div>
              <button
                type="button"
                className={icon}
                title={t('Sửa')}
                aria-label={t('Sửa thẻ: {question}', { question: card.question })}
                onClick={() => setAction({ kind: 'edit', card })}
              >
                <Pencil className="size-4" aria-hidden />
              </button>
              <button
                type="button"
                className={icon}
                title={t('Xóa')}
                aria-label={t('Xóa thẻ: {question}', { question: card.question })}
                onClick={() => setAction({ kind: 'delete', card })}
              >
                <Trash2 className="size-4" aria-hidden />
              </button>
            </li>
          ))}
        </ul>
      )}
      {action && (
        <CardDialog
          key={'card' in action ? `${action.kind}-${action.card.id}` : action.kind}
          action={action}
          url={url}
          onGenerate={generate}
          onSaved={() => setVersion((v) => v + 1)}
          onClose={close}
        />
      )}
    </div>
  )
}

type DialogProps = {
  action: Action
  url: string
  onGenerate: (range: object) => void
  onSaved: () => void
  onClose: () => void
}

function CardDialog({ action, url, onGenerate, onSaved, onClose }: DialogProps) {
  const t = useT()
  const toast = useToast()
  const card = 'card' in action ? action.card : undefined
  const [question, setQuestion] = useState(card?.question ?? '')
  const [answer, setAnswer] = useState(card?.answer ?? '')
  const [page, setPage] = useState(card?.page ? String(card.page) : '')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [error, setError] = useState('')

  async function run(request: () => Promise<unknown>, done: string) {
    try {
      await request()
      toast(done)
      onSaved()
      onClose()
    } catch (e) {
      setError(detailMessage(e, 'page'))
    }
  }

  const problem = error && (
    <p role="alert" className="text-sm text-red-700">
      {error}
    </p>
  )

  if (action.kind === 'delete') {
    return (
      <Dialog
        title={t('Xóa thẻ?')}
        confirmLabel={t('Xóa thẻ')}
        onClose={onClose}
        onConfirm={() => run(() => api.delete(`/cards/${card!.id}`), t('Đã xóa thẻ.'))}
      >
        <p className="break-words">{card!.question}</p>
        {problem}
      </Dialog>
    )
  }

  if (action.kind === 'generate') {
    const number = { type: 'number', min: 1, step: 1 } as const
    return (
      <Dialog
        title={t('Tạo thẻ bằng AI')}
        confirmLabel={t('Tạo thẻ')}
        onClose={onClose}
        onConfirm={async () => {
          if (!from !== !to || Number(from) > Number(to)) {
            return setError(
              t('Nhập cả hai ô bằng số nguyên, trang đầu không lớn hơn trang cuối (bỏ trống là cả tài liệu).'),
            )
          }
          onGenerate(from ? { pageFrom: Number(from), pageTo: Number(to) } : {})
          onClose()
        }}
      >
        <p className="text-sm text-slate-600">
          {t('Mỗi lần được tối đa 10 câu mới, tính một lượt tóm tắt trong ngày. Bỏ trống số trang là cả tài liệu.')}
        </p>
        <div className="grid grid-cols-2 gap-3">
          <Field label={t('Từ trang')} {...number} value={from} onChange={(e) => setFrom(e.target.value)} />
          <Field label={t('Đến trang')} {...number} value={to} onChange={(e) => setTo(e.target.value)} />
        </div>
        {problem}
      </Dialog>
    )
  }

  return (
    <Dialog
      title={card ? t('Sửa thẻ') : t('Tự thêm thẻ')}
      confirmLabel={t('Lưu')}
      onClose={onClose}
      onConfirm={async () => {
        if (!question.trim() || !answer.trim()) return setError(t('Vui lòng nhập cả câu hỏi và đáp án'))
        const body = { question, answer, page: page ? Number(page) : null }
        await run(
          () => (card ? api.put(`/cards/${card.id}`, body) : api.post(url, body)),
          card ? t('Đã lưu thẻ.') : t('Đã thêm thẻ.'),
        )
      }}
    >
      <Area label={t('Câu hỏi của thẻ')} rows={2} maxLength={500} value={question} onChange={setQuestion} />
      <Area label={t('Đáp án')} rows={4} maxLength={2000} value={answer} onChange={setAnswer} />
      <Field
        label={t('Trang nguồn (không bắt buộc)')}
        type="number"
        min={1}
        step={1}
        value={page}
        onChange={(e) => setPage(e.target.value)}
      />
      {problem}
    </Dialog>
  )
}

type AreaProps = { label: string; rows: number; maxLength: number; value: string; onChange: (value: string) => void }

function Area({ label, onChange, ...area }: AreaProps) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium">
        {label}
      </label>
      <textarea
        id={id}
        className="w-full rounded-lg border border-slate-300 bg-surface px-3 py-2"
        onChange={(e) => onChange(e.target.value)}
        {...area}
      />
    </div>
  )
}
