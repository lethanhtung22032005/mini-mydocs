import { Flame, GraduationCap } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { useTitle } from '../components/useTitle'
import { locale, useT } from '../i18n/i18n'
import { ReviewSession } from '../study/ReviewSession'

type Overview = {
  due: number
  reviewedToday: number
  streak: number
  upcoming: { date: string; count: number }[]
  decks: { documentId: number; title: string; total: number; due: number }[]
}

/** Ôn tập (FR-STU): `?review=all` hoặc `?review={id tài liệu}` là đang ôn. */
export function StudyPage() {
  const t = useT()
  useTitle(t('Ôn tập'))
  const [params, setParams] = useSearchParams()
  const review = params.get('review')
  const scope = review === 'all' || /^[1-9]\d{0,15}$/.test(review ?? '') ? review : null
  const exit = useCallback(() => setParams({}), [setParams])

  return (
    <>
      <h1 className="mb-4 text-2xl font-bold">{t('Ôn tập')}</h1>
      {scope ? <ReviewSession key={scope} scope={scope} onExit={exit} /> : <Decks />}
    </>
  )
}

function Decks() {
  const t = useT()
  const [data, setData] = useState<Overview>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let current = true
    api.get<Overview>('/study').then(
      (response) => current && setData(response.data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  if (error) {
    return (
      <ErrorState
        message={error}
        onRetry={() => {
          setError('')
          setVersion((v) => v + 1)
        }}
      />
    )
  }
  if (!data) return <Loading />
  if (data.decks.length === 0) {
    return (
      <Empty title={t('Chưa có thẻ ôn tập nào.')}>
        <p className="max-w-md">
          {t('Mở một tài liệu, chọn mục “Thẻ ôn tập” rồi để AI đặt câu hỏi từ nội dung tài liệu.')}
        </p>
        <Link to="/documents" className="btn-primary">
          {t('Chọn tài liệu')}
        </Link>
      </Empty>
    )
  }

  const most = Math.max(1, ...data.upcoming.map((d) => d.count))
  return (
    <div className="space-y-4">
      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <section className="flex flex-col items-start justify-between gap-5 rounded-lg bg-study-soft p-6">
          <div>
            <h2 className="text-3xl font-bold">
              {data.due > 0 ? t('{n} thẻ cần ôn hôm nay', { n: data.due }) : t('Hôm nay đã ôn xong')}
            </h2>
            <p className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-study">
              {data.streak > 0 && (
                <span className="flex items-center gap-1.5 font-semibold">
                  <Flame className="size-5" aria-hidden />
                  {t('{n} ngày liên tiếp', { n: data.streak })}
                </span>
              )}
              <span>{t('Hôm nay đã chấm {n} lượt', { n: data.reviewedToday })}</span>
            </p>
          </div>
          {data.due > 0 && (
            <Link to="/study?review=all" className="btn-primary gap-2">
              <GraduationCap className="size-5" aria-hidden />
              {t('Bắt đầu ôn')}
            </Link>
          )}
        </section>
        <section className="rounded-lg border border-slate-200 bg-surface p-4">
          <h2 className="mb-3 font-bold">{t('Lịch ôn 7 ngày tới')}</h2>
          <ol className="grid grid-cols-7 gap-1.5 text-center text-xs text-slate-600">
            {data.upcoming.map(({ date, count }) => (
              <li key={date} className="flex flex-col items-center gap-1">
                <span className="font-semibold text-slate-900 tabular-nums">{count}</span>
                <span className="flex h-20 w-full items-end rounded bg-slate-100" aria-hidden>
                  <span className="w-full rounded bg-study" style={{ height: `${(count / most) * 100}%` }} />
                </span>
                {new Date(`${date}T00:00`).toLocaleDateString(locale(), { weekday: 'short' })}
              </li>
            ))}
          </ol>
        </section>
      </div>
      <section className="rounded-lg border border-slate-200 bg-surface p-4">
        <h2 className="mb-1 font-bold">{t('Theo tài liệu')}</h2>
        <ul className="divide-y divide-slate-100">
          {data.decks.map((deck) => (
            <li key={deck.documentId} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3">
              <Link
                to={`/documents/${deck.documentId}?tab=cards`}
                className="min-w-0 flex-1 basis-48 font-medium break-words hover:text-link"
              >
                {deck.title}
              </Link>
              <span className="text-sm text-slate-600">{t('{n} thẻ', { n: deck.total })}</span>
              {deck.due > 0 ? (
                <Link to={`/study?review=${deck.documentId}`} className="btn-secondary px-3 py-1.5 text-sm">
                  {t('Ôn {n} thẻ', { n: deck.due })}
                </Link>
              ) : (
                <span className="text-sm text-ok">{t('Đã ôn xong')}</span>
              )}
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
