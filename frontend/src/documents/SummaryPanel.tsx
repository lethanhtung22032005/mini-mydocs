import { Sparkles } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { ErrorState, Loading } from '../components/states'
import { inFlight } from './inFlight'

type Summary = {
  overview: string
  keyPoints: { point: string; pages: number[] }[]
  keywords: string[]
  createdAt: string
}

const generating = inFlight<Summary>()

/** Bản đã lưu được đọc lại; chỉ gọi Gemini khi người dùng bấm (FR-SUM-05). */
export function SummaryPanel({ documentId, onPage }: { documentId: number; onPage: (page: number) => void }) {
  const [summary, setSummary] = useState<Summary | null>() // undefined: đang tải, null: chưa có
  const [loadError, setLoadError] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(() => Boolean(generating.get(documentId)))
  const [version, setVersion] = useState(0)
  const url = `/documents/${documentId}/summary`

  useEffect(() => {
    let current = true
    api.get<Summary>(url).then(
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
  }, [url, version])

  const follow = useCallback((request: Promise<Summary>) => {
    request.then(
      (data) => {
        setSummary(data)
        setBusy(false)
      },
      (e: unknown) => {
        setError(errorMessage(e)) // bản cũ, nếu có, vẫn giữ nguyên
        setBusy(false)
      },
    )
  }, [])

  useEffect(() => {
    const running = generating.get(documentId)
    if (running) follow(running)
  }, [documentId, follow])

  function generate() {
    setBusy(true)
    setError('')
    follow(generating.start(documentId, async () => (await api.post<Summary>(url)).data))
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
    <div className="space-y-3 text-sm">
      {error && <p className="notice-error">{error}</p>}
      {busy && <Loading label="Đang tóm tắt, tài liệu dài có thể mất vài phút…" />}
      {summary ? (
        <>
          <p className="leading-relaxed">{summary.overview}</p>
          <h3 className="font-bold">Ý chính</h3>
          <ul className="list-disc space-y-2 pl-5">
            {summary.keyPoints.map(({ point, pages }, i) => (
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
          <p className="text-xs text-slate-500">Tạo lúc {new Date(summary.createdAt).toLocaleString('vi-VN')}</p>
        </>
      ) : (
        !busy && <p className="text-slate-500">Chưa có bản tóm tắt cho tài liệu này.</p>
      )}
      <button type="button" disabled={busy} onClick={generate} className="btn-primary gap-2">
        <Sparkles className="size-4" aria-hidden />
        {summary ? 'Tạo lại' : 'Tạo tóm tắt'}
      </button>
    </div>
  )
}
