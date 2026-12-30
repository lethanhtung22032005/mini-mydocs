import { CircleCheck, FileText, X } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { msg, translate, useT } from '../i18n/i18n'
import { today, type Card, type Grade } from './types'

const GRADES = [
  ['AGAIN', msg('Quên'), 'bg-bad-soft text-bad'],
  ['HARD', msg('Khó'), 'bg-cats-soft text-cats'],
  ['GOOD', msg('Nhớ'), 'bg-ok-soft text-ok'],
  ['EASY', msg('Dễ'), 'bg-docs-soft text-docs'],
] as const

/** Thẻ vừa quên được hỏi lại sau vài thẻ khác, không hỏi lại ngay. */
const LATER = 4

/** Ôn lần lượt các thẻ đến hạn. `scope` là id tài liệu hoặc 'all'. */
export function ReviewSession({ scope, onExit }: { scope: string; onExit: () => void }) {
  const t = useT()
  const toast = useToast()
  const [queue, setQueue] = useState<Card[]>()
  const [done, setDone] = useState(0)
  const moved = useRef(false)
  const [shown, setShown] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [batch, setBatch] = useState(0)
  const answer = useRef<HTMLDivElement>(null)
  const question = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    let current = true
    const params = scope === 'all' ? {} : { documentId: scope }
    api.get<Card[]>('/study/queue', { params }).then(
      ({ data }) => current && setQueue(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [scope, batch])

  const card = queue?.[0]
  const position = card ? card.id : Boolean(queue)

  // nút vừa bấm biến mất nên đưa focus tới nội dung mới, trình đọc màn hình cũng đọc theo
  useEffect(() => {
    if (shown) answer.current?.focus()
    else if (moved.current) question.current?.focus()
  }, [shown, position])

  const grade = useCallback(
    async (value: Grade) => {
      if (!queue?.length || saving) return
      const [now, ...rest] = queue
      const next = (cards: Card[]) => {
        moved.current = true
        setShown(false)
        if (cards.length) setQueue(cards)
        else {
          // mỗi lần máy chủ chỉ trả một phần: hỏi xem còn thẻ nào không
          setQueue(undefined)
          setBatch((n) => n + 1)
        }
      }
      setSaving(true)
      try {
        const { data } = await api.post<Card>(`/cards/${now.id}/review`, { grade: value, reviews: now.reviews })
        // tab khác đã chấm rồi thì thẻ có thể không còn đến hạn hôm nay
        if (value === 'AGAIN' && data.dueOn <= today()) rest.splice(LATER, 0, data)
        setDone((n) => n + 1)
        next(rest)
      } catch (e) {
        if (apiError(e).code === 'NOT_FOUND') {
          toast(translate('Thẻ này đã bị xóa nên được bỏ qua.'))
          next(rest)
        } else toast(errorMessage(e), 'error')
      } finally {
        setSaving(false)
      }
    },
    [queue, saving, toast],
  )

  useEffect(() => {
    if (!card) return
    const onKey = (event: KeyboardEvent) => {
      if (event.ctrlKey || event.metaKey || event.altKey || event.repeat) return
      const target = event.target as HTMLElement
      if (target.closest('input, textarea, select')) return
      if (!shown && event.key === ' ' && !target.closest('button, a')) {
        event.preventDefault() // không cuộn trang
        setShown(true)
      }
      const choice = GRADES[Number(event.key) - 1]
      if (shown && choice) void grade(choice[0])
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [card, shown, grade])

  if (error) {
    return (
      <ErrorState
        message={error}
        onRetry={() => {
          setError('')
          setBatch((n) => n + 1)
        }}
      />
    )
  }
  if (!queue) return <Loading />
  if (!card) {
    return (
      <div className="mx-auto flex max-w-xl flex-col items-center gap-4 py-16 text-center">
        <CircleCheck className="size-12 text-ok" aria-hidden />
        <h2 ref={question} tabIndex={-1} className="text-xl font-bold outline-none">
          {t('Hết thẻ cần ôn hôm nay')}
        </h2>
        {done > 0 && <p className="text-slate-600">{t('Bạn vừa ôn {n} lượt.', { n: done })}</p>}
        <button type="button" className="btn-primary" onClick={onExit}>
          {t('Về trang Ôn tập')}
        </button>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-2xl">
      <div className="mb-4 flex items-center gap-3">
        <progress
          className="flex-1"
          max={done + queue.length}
          value={done}
          aria-label={t('Tiến độ ôn: đã chấm {done}, còn {left} thẻ', { done, left: queue.length })}
        />
        <span className="text-sm text-slate-600 tabular-nums">{t('Còn {n}', { n: queue.length })}</span>
        <button
          type="button"
          onClick={onExit}
          disabled={saving}
          aria-label={t('Dừng ôn')}
          title={t('Dừng ôn')}
          className="cursor-pointer rounded p-1.5 hover:bg-slate-100"
        >
          <X className="size-5" aria-hidden />
        </button>
      </div>
      <article className="flex min-h-80 flex-col rounded-lg border border-slate-200 bg-surface p-6 sm:p-8">
        <p className="mb-3 truncate text-sm text-slate-500">{card.documentTitle}</p>
        <h2 ref={question} tabIndex={-1} className="text-xl leading-snug font-semibold break-words outline-none">
          {card.question}
        </h2>
        {shown ? (
          <div ref={answer} tabIndex={-1} className="mt-5 border-t border-slate-200 pt-5 outline-none">
            <p className="leading-relaxed break-words whitespace-pre-line">{card.answer}</p>
            {card.page && (
              <Link
                to={`/documents/${card.documentId}?page=${card.page}`}
                className="mt-4 inline-flex items-center gap-1.5 text-sm font-medium text-link"
              >
                <FileText className="size-4" aria-hidden />
                {t('Xem trang {page} trong tài liệu', { page: card.page })}
              </Link>
            )}
          </div>
        ) : (
          <div className="mt-auto pt-8">
            <button type="button" className="btn-primary w-full" onClick={() => setShown(true)}>
              {t('Hiện đáp án')}
            </button>
          </div>
        )}
      </article>
      {shown && (
        <div
          className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-4"
          role="group"
          aria-label={t('Bạn nhớ câu này thế nào?')}
        >
          {GRADES.map(([value, label, tone]) => (
            <button
              key={value}
              type="button"
              disabled={saving}
              onClick={() => void grade(value)}
              className={`cursor-pointer rounded-lg px-3 py-3 font-semibold disabled:opacity-60 ${tone}`}
            >
              {t(label)}{' '}
              <span className="block text-xs font-normal">
                {card.next[value] === 0 ? t('hỏi lại hôm nay') : t('sau {n} ngày', { n: card.next[value] })}
              </span>
            </button>
          ))}
        </div>
      )}
      <p className="mt-4 hidden text-center text-sm text-slate-500 lg:block">
        {t('Phím cách để lật thẻ, phím 1–4 để chấm.')}
      </p>
    </div>
  )
}
