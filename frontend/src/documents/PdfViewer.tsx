import { ChevronLeft, ChevronRight, MoveHorizontal, ZoomIn, ZoomOut } from 'lucide-react'
import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { ErrorState, Loading } from '../components/states'
import { Document, Page } from './pdf'
import { highlightItem, normalize } from './sourceHighlight'
import { useT } from '../i18n/i18n'

const MIN = 0.5
const MAX = 2
const STEP = 0.25
const button = 'cursor-pointer rounded p-2 hover:bg-slate-100 disabled:cursor-default disabled:opacity-30'

/** Đoạn nguồn cần tô sáng, chỉ có hiệu lực ở đúng trang của nó. */
export type SourceHighlight = { page: number; text: string }

type Props = { documentId: number; page: number; onPage: (page: number) => void; highlight?: SourceHighlight }

export function PdfViewer({ documentId, page, onPage, highlight }: Props) {
  const t = useT()
  const [file, setFile] = useState<Blob>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)
  const [pages, setPages] = useState(0)
  const [zoom, setZoom] = useState<number | null>(null) // null: vừa chiều rộng
  const [width, setWidth] = useState(600)
  const [originalWidth, setOriginalWidth] = useState(0)
  const [locked, setLocked] = useState(false)
  const frame = useRef<HTMLDivElement>(null)

  // Tải qua axios để có access token và tự làm mới khi hết hạn
  useEffect(() => {
    let current = true
    api.get<Blob>(`/documents/${documentId}/file`, { responseType: 'blob' }).then(
      ({ data }) => current && setFile(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [documentId, version])

  useEffect(() => {
    const element = frame.current
    if (!element) return
    const measure = () => setWidth(element.clientWidth || 600)
    measure()
    // Khung còn đổi bề rộng khi trang xuất hiện thanh cuộn, không chỉ khi đổi cỡ cửa sổ
    if (typeof ResizeObserver === 'undefined') return // jsdom không có
    const observer = new ResizeObserver(measure)
    observer.observe(element)
    return () => observer.disconnect()
  }, [file])

  const loaded = useCallback(({ numPages }: { numPages: number }) => setPages(numPages), [])

  // Mặc định pdf.js hỏi mật khẩu bằng prompt() và hỏi lại mãi khi bấm Hủy
  const passwordNeeded = useCallback(() => setLocked(true), [])
  const pageLoaded = useCallback((p: { originalWidth: number }) => setOriginalWidth(p.originalWidth), [])

  // ?page=n ngoài phạm vi thì mở trang 1 (FR-VIEW-03)
  const shown = pages && (page < 1 || page > pages) ? 1 : page

  const excerpt = useMemo(() => (highlight ? normalize(highlight.text) : ''), [highlight])
  const renderText = useMemo(
    () =>
      excerpt && highlight?.page === shown ? ({ str }: { str: string }) => highlightItem(str, excerpt) : undefined,
    [excerpt, highlight?.page, shown],
  )
  // Đưa đoạn được tô vào tầm nhìn khi text layer vẽ xong
  const textReady = useCallback(
    () => frame.current?.querySelector('mark')?.scrollIntoView?.({ block: 'center', behavior: 'smooth' }),
    [],
  )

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
  if (!file) return <Loading label={t('Đang tải file…')} />

  if (locked) {
    return <p className="notice-warn">{t('PDF này được đặt mật khẩu nên không xem được ở đây. Bạn có thể tải về.')}</p>
  }

  // Đang "Vừa" thì tỉ lệ thật là bề rộng khung chia bề rộng trang gốc
  const scale = zoom ?? (originalWidth ? width / originalWidth : 1)
  const zoomBy = (delta: number) => setZoom(Math.min(MAX, Math.max(MIN, scale + delta)))

  return (
    <div className="rounded-lg border border-slate-200 bg-surface">
      <div className="flex flex-wrap items-center justify-center gap-1 border-b border-slate-200 p-2 text-sm">
        <button
          type="button"
          aria-label={t('Trang trước')}
          className={button}
          disabled={shown <= 1}
          onClick={() => onPage(shown - 1)}
        >
          <ChevronLeft className="size-4" />
        </button>
        <PageInput key={shown} page={shown} pages={pages} onPage={onPage} />
        <button
          type="button"
          aria-label={t('Trang sau')}
          className={button}
          disabled={shown >= pages}
          onClick={() => onPage(shown + 1)}
        >
          <ChevronRight className="size-4" />
        </button>
        <button
          type="button"
          aria-label={t('Thu nhỏ')}
          className={button}
          disabled={scale <= MIN}
          onClick={() => zoomBy(-STEP)}
        >
          <ZoomOut className="size-4" />
        </button>
        <span className="min-w-12 text-center whitespace-nowrap">
          {zoom === null ? t('Vừa') : `${Math.round(zoom * 100)}%`}
        </span>
        <button
          type="button"
          aria-label={t('Phóng to')}
          className={button}
          disabled={scale >= MAX}
          onClick={() => zoomBy(STEP)}
        >
          <ZoomIn className="size-4" />
        </button>
        <button
          type="button"
          aria-label={t('Vừa chiều rộng')}
          title={t('Vừa chiều rộng')}
          className={button}
          onClick={() => setZoom(null)}
        >
          <MoveHorizontal className="size-4" />
        </button>
      </div>
      {/* Chỉ vẽ trang đang xem; phóng to thì cuộn trong khung, không kéo cả trang */}
      <div
        ref={frame}
        // Vừa rộng thì không có gì để cuộn ngang; Chrome đôi khi giữ lại thanh cuộn ngang thừa
        className={`max-h-[75vh] [scrollbar-gutter:stable] ${zoom === null ? 'overflow-x-hidden overflow-y-auto' : 'overflow-auto'}`}
      >
        <Document
          suspense={false}
          file={file}
          onLoadSuccess={loaded}
          onPassword={passwordNeeded}
          loading={<Loading />}
          error={<p className="p-8 text-center text-red-700">{t('Không mở được file PDF này.')}</p>}
        >
          {pages > 0 && (
            <Page
              pageNumber={shown}
              width={zoom === null ? width : undefined}
              scale={zoom ?? 1}
              onLoadSuccess={pageLoaded}
              customTextRenderer={renderText}
              onRenderTextLayerSuccess={textReady}
            />
          )}
        </Document>
      </div>
    </div>
  )
}

function PageInput({ page, pages, onPage }: { page: number; pages: number; onPage: (page: number) => void }) {
  const t = useT()
  const [value, setValue] = useState(String(page))

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!pages) return // file chưa mở xong, chưa biết có bao nhiêu trang
    const wanted = Math.min(pages, Math.max(1, Math.trunc(Number(value)) || page))
    setValue(String(wanted))
    onPage(wanted)
  }

  return (
    <form onSubmit={submit} className="flex items-center gap-1">
      <input
        aria-label={t('Trang đang xem')}
        inputMode="numeric"
        value={value}
        onChange={(e) => setValue(e.target.value)}
        className="w-14 rounded border border-slate-300 px-2 py-1 text-center"
      />
      <span>/ {pages || '…'}</span>
    </form>
  )
}
