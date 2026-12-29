import { FileDown, Printer, Sparkles } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { ErrorState, Loading } from '../components/states'
import { downloadMarkdown, printSummary, removePrintSheet } from './exportSummary'
import { inFlight } from './inFlight'
import type { Summary } from './summaryTypes'

type Style = 'KEY_POINTS' | 'BRIEF' | 'DETAILED' | 'QUIZ'
type Variant = { style: Style; pageFrom: number; pageTo: number }

const STYLES: Record<Style, string> = {
  KEY_POINTS: 'Ý chính',
  BRIEF: 'Ngắn',
  DETAILED: 'Chi tiết',
  QUIZ: 'Câu hỏi ôn tập',
}

const label = ({ style, pageFrom, pageTo }: Variant) =>
  STYLES[style] + (pageFrom ? ` · trang ${pageFrom}–${pageTo}` : '')

const generating = inFlight<Summary, string>()

type Props = { documentId: number; title: string; onPage: (page: number) => void }

/** Chọn kiểu và khoảng trang (FR-SUM-08); mỗi lựa chọn là một bản lưu riêng. */
export function SummaryPanel({ documentId, title, onPage }: Props) {
  const [style, setStyle] = useState<Style>('KEY_POINTS')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [saved, setSaved] = useState<Variant[]>([])
  const [savedVersion, setSavedVersion] = useState(0)
  const refresh = useCallback(() => setSavedVersion((v) => v + 1), [])

  useEffect(() => {
    let current = true
    // danh sách chỉ để mở nhanh; lỗi thì vẫn xem và tạo được
    api.get<Variant[]>(`/documents/${documentId}/summaries`).then(
      ({ data }) => current && setSaved(data),
      () => {},
    )
    return () => {
      current = false
    }
  }, [documentId, savedVersion])

  const whole = !from && !to
  const integers = Number.isInteger(Number(from)) && Number.isInteger(Number(to))
  const valid = whole || (integers && Number(from) >= 1 && Number(from) <= Number(to))
  const variant: Variant = { style, pageFrom: Number(from), pageTo: Number(to) }
  const page = 'w-24 rounded-lg border border-slate-300 px-2 py-1.5'

  return (
    <div className="space-y-3 text-sm">
      <div className="flex flex-wrap items-center gap-2">
        <select
          aria-label="Kiểu tóm tắt"
          value={style}
          onChange={(e) => setStyle(e.target.value as Style)}
          className="rounded-lg border border-slate-300 bg-white px-2 py-1.5"
        >
          {Object.entries(STYLES).map(([value, name]) => (
            <option key={value} value={value}>
              {name}
            </option>
          ))}
        </select>
        <input
          type="number"
          min={1}
          aria-label="Từ trang"
          placeholder="Từ trang"
          className={page}
          value={from}
          onChange={(e) => setFrom(e.target.value)}
        />
        <input
          type="number"
          min={1}
          aria-label="Đến trang"
          placeholder="Đến trang"
          className={page}
          value={to}
          onChange={(e) => setTo(e.target.value)}
        />
      </div>
      {saved.length > 0 && (
        <ul className="flex flex-wrap items-center gap-1.5" aria-label="Bản đã lưu">
          {saved.map((v) => (
            <li key={label(v)}>
              <button
                type="button"
                className="cursor-pointer rounded-full border border-slate-300 px-2.5 py-1 text-xs"
                onClick={() => {
                  setStyle(v.style)
                  setFrom(v.pageFrom ? String(v.pageFrom) : '')
                  setTo(v.pageTo ? String(v.pageTo) : '')
                }}
              >
                {label(v)}
              </button>
            </li>
          ))}
        </ul>
      )}
      {valid ? (
        <SummaryView
          key={`${style}:${from}:${to}`}
          documentId={documentId}
          title={title}
          variant={variant}
          onPage={onPage}
          onSaved={refresh}
        />
      ) : (
        <p className="text-slate-500">
          Nhập cả hai ô bằng số nguyên, trang đầu không lớn hơn trang cuối (bỏ trống là cả tài liệu).
        </p>
      )}
    </div>
  )
}

/** Bản đã lưu được đọc lại; chỉ gọi Gemini khi người dùng bấm (FR-SUM-05). */
function SummaryView({
  documentId,
  title,
  variant,
  onPage,
  onSaved,
}: Props & { variant: Variant; onSaved: () => void }) {
  const { style, pageFrom, pageTo } = variant
  const key = `${documentId}:${style}:${pageFrom}:${pageTo}`
  const [summary, setSummary] = useState<Summary | null>() // undefined: đang tải, null: chưa có
  const [loadError, setLoadError] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(() => Boolean(generating.get(key)))
  const [version, setVersion] = useState(0)
  const url = `/documents/${documentId}/summary`

  // không để trang in ở lại cho trang khác hay người đăng nhập sau, kể cả khi không có sự kiện afterprint
  useEffect(() => removePrintSheet, [])

  useEffect(() => {
    let current = true
    const params = { style, ...(pageFrom ? { from: pageFrom, to: pageTo } : {}) }
    api.get<Summary>(url, { params }).then(
      ({ data }) => current && setSummary(data),
      (e: unknown) => {
        if (!current) return
        if (apiError(e).code === 'SUMMARY_NOT_FOUND') setSummary(null)
        else setLoadError(errorMessage(e))
      },
    )
    return () => {
      current = false
    }
  }, [url, style, pageFrom, pageTo, version])

  const follow = useCallback(
    (request: Promise<Summary>) => {
      request.then(
        (data) => {
          setSummary(data)
          setBusy(false)
          onSaved()
        },
        (e: unknown) => {
          setError(apiError(e).details?.pageFrom ?? errorMessage(e)) // bản cũ, nếu có, vẫn giữ nguyên
          setBusy(false)
        },
      )
    },
    [onSaved],
  )

  useEffect(() => {
    const running = generating.get(key)
    if (running) follow(running)
  }, [key, follow])

  function generate() {
    setBusy(true)
    setError('')
    const body = pageFrom ? variant : { style }
    follow(generating.start(key, async () => (await api.post<Summary>(url, body)).data))
  }

  if (loadError) {
    return (
      <ErrorState
        message={loadError}
        onRetry={() => {
          setLoadError('')
          setVersion((v) => v + 1)
        }}
      />
    )
  }
  if (summary === undefined) return <Loading />

  return (
    <div className="space-y-3">
      {error && <p className="notice-error">{error}</p>}
      {busy && <Loading label="Đang tóm tắt, tài liệu dài có thể mất vài phút…" />}
      {summary ? (
        <>
          <p className="leading-relaxed">{summary.overview}</p>
          <h3 className="font-bold">{style === 'QUIZ' ? 'Câu hỏi' : 'Ý chính'}</h3>
          <ul className="list-disc space-y-2 pl-5">
            {summary.keyPoints.map(({ point, pages, answer }, i) => (
              <li key={i}>
                <span>{point}</span>{' '}
                {pages.map((page) => (
                  <button
                    key={page}
                    type="button"
                    onClick={() => onPage(page)}
                    className="mr-1 cursor-pointer rounded bg-indigo-50 px-1.5 text-xs font-medium text-primary"
                  >
                    Trang {page}
                  </button>
                ))}
                {answer && (
                  <details className="mt-1">
                    <summary className="cursor-pointer text-primary">Đáp án</summary>
                    <p className="mt-1">{answer}</p>
                  </details>
                )}
              </li>
            ))}
          </ul>
          <ul className="flex flex-wrap gap-1.5" aria-label="Từ khóa">
            {summary.keywords.map((keyword, i) => (
              <li key={i} className="rounded-full bg-slate-100 px-2.5 py-1 text-xs">
                {keyword}
              </li>
            ))}
          </ul>
          <div className="flex flex-wrap gap-2">
            {(
              [
                ['Tải Markdown', FileDown, downloadMarkdown],
                ['Xuất PDF', Printer, printSummary],
              ] as const
            ).map(([name, Icon, save]) => (
              <button
                key={name}
                type="button"
                className="flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-1.5"
                onClick={() => save({ title, heading: label(variant), summary })}
              >
                <Icon className="size-4" aria-hidden />
                {name}
              </button>
            ))}
          </div>
          <p className="text-xs text-slate-500">Tạo lúc {new Date(summary.createdAt).toLocaleString('vi-VN')}</p>
        </>
      ) : (
        !busy && (
          <p className="text-slate-500">
            {style === 'KEY_POINTS' && !pageFrom
              ? 'Chưa có bản tóm tắt cho tài liệu này.'
              : 'Chưa có bản tóm tắt cho kiểu và khoảng trang đang chọn.'}
          </p>
        )
      )}
      <button type="button" disabled={busy} onClick={generate} className="btn-primary gap-2">
        <Sparkles className="size-4" aria-hidden />
        {summary ? 'Tạo lại' : 'Tạo tóm tắt'}
      </button>
    </div>
  )
}
