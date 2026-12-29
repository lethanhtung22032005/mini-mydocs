import { BookOpenText, Download, LoaderCircle, RefreshCw, TriangleAlert } from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import Markdown, { type Components } from 'react-markdown'
import { Link, NavLink, useParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { useTitle } from '../components/useTitle'
import { locale, translate, useT } from '../i18n/i18n'

type PageInfo = {
  slug: string
  title: string
  documentId: number | null
  status: 'READY' | 'FAILED'
  generatedAt: string | null
  hasContent: boolean
}
type Status = {
  running: boolean
  total: number
  done: number
  failed: number
  stopped: boolean
  updatedAt: string | null
  pendingDocuments: number
  pages: PageInfo[]
}
type Page = Omit<PageInfo, 'hasContent'> & { content: string }

const INDEX = 'muc-luc'
const POLL_MS = 1500

/** Chỉ liên kết trong ứng dụng (trang wiki, tài liệu gốc) mới bấm được; liên kết khác hiện như chữ thường. */
const COMPONENTS: Components = {
  a: ({ href, children }) =>
    href && /^\/(wiki|documents)\//.test(href) ? (
      <Link to={href} className="font-medium text-link underline-offset-2 hover:underline">
        {children}
      </Link>
    ) : (
      <span>{children}</span>
    ),
}

function finishedNotice(status: Status) {
  if (status.stopped) {
    return {
      text: translate(
        'AI đang bận hoặc đã hết lượt dùng nên wiki dừng giữa chừng. Các tài liệu còn lại sẽ được tạo ở lần cập nhật sau.',
      ),
      warn: true,
    }
  }
  if (status.failed > 0) {
    return {
      text: translate('{n} trang chưa tạo được, sẽ thử lại ở lần cập nhật sau.', { n: status.failed }),
      warn: true,
    }
  }
  return { text: translate('Đã cập nhật wiki.'), warn: false }
}

const time = (iso: string) => new Date(iso).toLocaleString(locale())

/** Wiki cá nhân do AI viết từ tài liệu (FR-WIKI-04). */
export function WikiPage() {
  const t = useT()
  const slug = useParams().slug ?? INDEX
  const toast = useToast()
  const [status, setStatus] = useState<Status>()
  const [statusError, setStatusError] = useState('')
  const [page, setPage] = useState<Page | { slug: string; missing: true } | { slug: string; error: string }>()
  const [version, setVersion] = useState(0)
  const [starting, setStarting] = useState(false)
  const [notice, setNotice] = useState<{ text: string; warn: boolean }>()
  const wasRunning = useRef(false)

  /** Nhận trạng thái mới; vừa chạy xong thì báo kết quả và đọc lại trang đang xem. */
  const receive = useCallback((data: Status) => {
    setStatus(data)
    if (data.running) {
      wasRunning.current = true
      return
    }
    if (!wasRunning.current) return
    wasRunning.current = false
    setVersion((v) => v + 1)
    setNotice(finishedNotice(data))
  }, [])

  const loadStatus = useCallback(() => {
    return api.get<Status>('/wiki').then(
      ({ data }) => {
        setStatusError('')
        receive(data)
      },
      (e: unknown) => setStatusError(errorMessage(e)),
    )
  }, [receive])

  useEffect(() => {
    void loadStatus()
  }, [loadStatus])

  // Đang chạy thì hỏi lại tiến độ
  useEffect(() => {
    if (!status?.running) return
    const timer = setTimeout(() => void loadStatus(), POLL_MS)
    return () => clearTimeout(timer)
  }, [status, loadStatus])

  const hasPages = (status?.pages.length ?? 0) > 0
  useEffect(() => {
    if (!hasPages && slug === INDEX) return
    let current = true
    api.get<Page>(`/wiki/pages/${encodeURIComponent(slug)}`).then(
      ({ data }) => current && setPage(data),
      (e: unknown) => {
        if (!current) return
        const missing = (e as { response?: { status?: number } }).response?.status === 404
        setPage(missing ? { slug, missing: true } : { slug, error: errorMessage(e) })
      },
    )
    return () => {
      current = false
    }
  }, [slug, version, hasPages])

  const shown = page?.slug === slug ? page : undefined
  useTitle(shown && 'title' in shown ? `Wiki: ${slug === INDEX ? t('Mục lục wiki') : shown.title}` : t('Wiki'))

  async function build() {
    setStarting(true)
    setNotice(undefined)
    try {
      const { data } = await api.post<Status>('/wiki/build')
      receive(data)
    } catch (e) {
      setNotice({ text: errorMessage(e), warn: true })
    } finally {
      setStarting(false)
    }
  }

  async function exportZip() {
    try {
      const { data } = await api.get<Blob>('/wiki/export', { responseType: 'blob' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(data)
      link.download = 'wiki.zip'
      link.click()
      setTimeout(() => URL.revokeObjectURL(link.href), 1000)
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  if (!status) {
    return statusError ? <ErrorState message={statusError} onRetry={() => void loadStatus()} /> : <Loading />
  }

  const running = status.running
  let body: ReactNode
  if (!hasPages) {
    body = (
      <Empty title={t('Wiki chưa có trang nào')}>
        <p>{t('Bấm “Cập nhật wiki” để AI viết mỗi tài liệu sẵn sàng thành một trang, kèm mục lục.')}</p>
      </Empty>
    )
  } else if (!shown) {
    body = <Loading />
  } else if ('missing' in shown) {
    body = (
      <Empty title={t('Không tìm thấy trang wiki này.')}>
        <Link to="/wiki" className="font-medium text-link">
          {t('Về mục lục')}
        </Link>
      </Empty>
    )
  } else if ('error' in shown) {
    body = <ErrorState message={shown.error} onRetry={() => setVersion((v) => v + 1)} />
  } else {
    body = (
      <article className="space-y-3 break-words leading-relaxed text-slate-700 [&_blockquote]:border-l-4 [&_blockquote]:border-slate-200 [&_blockquote]:pl-3 [&_blockquote]:text-slate-500 [&_h1]:text-2xl [&_h1]:font-semibold [&_h1]:text-slate-900 [&_h2]:mt-6 [&_h2]:text-lg [&_h2]:font-semibold [&_h2]:text-slate-900 [&_h3]:font-semibold [&_hr]:my-6 [&_hr]:border-slate-200 [&_li]:mt-1 [&_ol]:list-decimal [&_ol]:pl-5 [&_strong]:text-slate-900 [&_ul]:list-disc [&_ul]:pl-5">
        {shown.status === 'FAILED' && (
          <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800">
            <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden />
            {shown.generatedAt
              ? t('Lần cập nhật gần nhất không tạo được trang này; đang hiện bản cũ. Hãy cập nhật wiki lại sau.')
              : t('Lần cập nhật gần nhất không tạo được trang này. Hãy cập nhật wiki lại sau.')}
          </p>
        )}
        <Markdown disallowedElements={['img']} unwrapDisallowed components={COMPONENTS}>
          {shown.content}
        </Markdown>
        {shown.generatedAt && (
          <p className="pt-2 text-xs text-slate-500">{t('Tạo lúc {time}', { time: time(shown.generatedAt) })}</p>
        )}
      </article>
    )
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-xl font-semibold text-slate-900">
            <BookOpenText className="size-6 text-wiki" aria-hidden />
            {t('Wiki')}
          </h2>
          <p className="mt-1 text-sm text-slate-500">
            {status.updatedAt
              ? t('Cập nhật lần cuối {time}', { time: time(status.updatedAt) })
              : t('Chưa cập nhật lần nào')}
            {status.pendingDocuments > 0 &&
              !running &&
              ` · ${t('{n} tài liệu chưa có trong wiki', { n: status.pendingDocuments })}`}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className="btn-primary gap-2"
            disabled={running || starting}
            onClick={() => void build()}
          >
            {running || starting ? (
              <LoaderCircle className="size-4 animate-spin" aria-hidden />
            ) : (
              <RefreshCw className="size-4" aria-hidden />
            )}{' '}
            {t('Cập nhật wiki')}
          </button>
          {hasPages && (
            <button type="button" className="btn-secondary gap-2" onClick={() => void exportZip()}>
              <Download className="size-4" aria-hidden />
              {t('Tải .zip')}
            </button>
          )}
        </div>
      </div>

      <div role="status" aria-live="polite">
        {running && (
          <div className="rounded-lg border border-indigo-100 bg-indigo-50 p-3 text-sm text-slate-700">
            <p>{t('Đang cập nhật {done}/{total} tài liệu…', { done: status.done, total: status.total })}</p>
            <div className="mt-2 h-1.5 overflow-hidden rounded bg-indigo-100">
              <div
                className="h-full bg-primary transition-all"
                style={{ width: `${status.total ? (100 * status.done) / status.total : 0}%` }}
              />
            </div>
          </div>
        )}
        {!running && notice && (
          <p
            className={`rounded-lg border p-3 text-sm ${
              notice.warn
                ? 'border-amber-200 bg-amber-50 text-amber-800'
                : 'border-emerald-300 bg-emerald-50 text-emerald-900'
            }`}
          >
            {notice.text}
          </p>
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-[16rem_minmax(0,1fr)]">
        {hasPages && (
          <nav
            aria-label={t('Trang wiki')}
            className="max-h-64 overflow-y-auto rounded-lg border border-slate-200 bg-surface p-2 lg:max-h-[70vh]"
          >
            <ul className="space-y-0.5">
              {status.pages.map((p) => (
                <li key={p.slug}>
                  <NavLink
                    to={p.slug === INDEX ? '/wiki' : `/wiki/${p.slug}`}
                    end
                    className={({ isActive }) =>
                      `flex items-center gap-2 rounded-md px-3 py-2 text-sm ${
                        isActive || (p.slug === slug && p.slug !== INDEX)
                          ? 'bg-indigo-50 font-medium text-link'
                          : 'text-slate-700 hover:bg-slate-50'
                      }`
                    }
                  >
                    <span className="min-w-0 flex-1 truncate">{p.slug === INDEX ? t('Mục lục wiki') : p.title}</span>
                    {p.status === 'FAILED' && (
                      <TriangleAlert
                        className="size-4 shrink-0 text-amber-600"
                        aria-label={t('Lần tạo gần nhất bị lỗi')}
                      />
                    )}
                  </NavLink>
                </li>
              ))}
            </ul>
          </nav>
        )}
        <section className="min-w-0 rounded-lg border border-slate-200 bg-surface p-4 sm:p-6">{body}</section>
      </div>
    </div>
  )
}
