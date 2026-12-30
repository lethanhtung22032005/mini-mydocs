import { isAxiosError } from 'axios'
import { ArrowLeft, Download } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { useTitle } from '../components/useTitle'
import { AiTabs } from '../documents/AiTabs'
import { PdfViewer, type SourceHighlight } from '../documents/PdfViewer'
import { FavoriteButton } from '../documents/FavoriteButton'
import { formatSize, STATUS_LABELS, type Doc, type SourceState } from '../documents/types'
import { locale, useT } from '../i18n/i18n'
import { serverText } from '../i18n/serverText'

function Back() {
  const t = useT()
  return (
    <Link to="/documents" className="inline-flex items-center gap-1 text-sm font-medium text-link">
      <ArrowLeft className="size-4" aria-hidden />
      {t('Về Tài liệu của tôi')}
    </Link>
  )
}

/** Máy chủ đổi file Word sang PDF khi xử lý; trình xem và trích dẫn dùng bản PDF đó. */
const isWord = (doc: Doc) => /\.docx?$/i.test(doc.originalName)
const extension = (doc: Doc) => doc.originalName.split('.').pop()!.toLowerCase()

export default function DocumentPage() {
  const id = Number(useParams().id)
  // Đổi tài liệu thì dựng lại từ đầu, không mang theo dữ liệu của tài liệu trước
  return <Detail key={id} id={id} />
}

function Detail({ id }: { id: number }) {
  const t = useT()
  const [doc, setDoc] = useState<Doc>()
  const [error, setError] = useState<{ missing: boolean; message: string }>()
  const [version, setVersion] = useState(0)
  const [retry, setRetry] = useState(0)
  const [params, setParams] = useSearchParams()
  const page = Math.trunc(Number(params.get('page'))) || 1
  // Mở từ nguồn ở AI Chat hoặc kết quả tìm kiếm: tô sáng đoạn trích, bỏ dấu "…" cho biết chữ bị cắt
  const state = useLocation().state as Partial<SourceState> | null
  const [source, setSource] = useState<SourceHighlight | undefined>(() =>
    typeof state?.excerpt === 'string' ? { page, text: state.excerpt.replace(/^…|…$/g, '') } : undefined,
  )
  const toast = useToast()
  useTitle(doc?.title ?? t('Tài liệu')) // không để sót tiêu đề của trang trước
  const viewer = useRef<HTMLDivElement>(null)

  useEffect(() => {
    let current = true
    api.get<Doc>(`/documents/${id}`).then(
      ({ data }) => current && setDoc(data),
      (e: unknown) => {
        if (!current) return
        const missing = isAxiosError(e) && e.response?.status === 404
        setError({ missing, message: errorMessage(e) })
        setRetry((r) => r + 1) // lỗi tạm thời khi đang hỏi lại thì vẫn hỏi tiếp
      },
    )
    return () => {
      current = false
    }
  }, [id, version])

  // Đang xử lý thì hỏi lại để tab AI mở được khi sẵn sàng (FR-DOC-06)
  useEffect(() => {
    if (error?.missing || (doc?.status !== 'UPLOADED' && doc?.status !== 'PROCESSING')) return
    const timer = setTimeout(() => setVersion((v) => v + 1), 3000)
    return () => clearTimeout(timer)
  }, [doc, retry, error?.missing])

  const goTo = useCallback(
    (next: number) =>
      setParams(
        (current) => {
          const query = new URLSearchParams(current)
          query.set('page', String(next))
          return query
        },
        { replace: true },
      ),
    [setParams],
  )

  // Màn hình nhỏ: viewer nằm phía trên nên phải cuộn tới
  function showPage(next: number, excerpt?: string) {
    setSource(excerpt ? { page: next, text: excerpt } : undefined)
    goTo(next)
    viewer.current?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' })
  }

  /** `original`: file gốc (PDF hoặc Word); không thì bản PDF máy chủ đã đổi từ Word. */
  async function download(original: boolean) {
    try {
      const { data } = await api.get<Blob>(`/documents/${id}/file`, {
        params: original ? { download: true } : undefined,
        responseType: 'blob',
      })
      const suffix = doc!.ocr ? ` (${t('có chữ')})` : ''
      const link = document.createElement('a')
      link.href = URL.createObjectURL(data)
      link.download = original && isWord(doc!) ? doc!.originalName : `${doc!.title}${original ? '' : suffix}.pdf`
      link.click()
      URL.revokeObjectURL(link.href)
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const saving = useRef(false)
  async function toggleFavorite() {
    if (saving.current) return
    saving.current = true
    try {
      const { data } = await api.patch<Doc>(`/documents/${id}`, { favorite: !doc!.favorite })
      setDoc(data)
      setVersion((v) => v + 1) // bỏ lần hỏi trạng thái đang chờ, nó có thể mang giá trị cũ
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
    saving.current = false
  }

  if (error && (error.missing || !doc)) {
    return error.missing ? (
      <Empty title={t('Không tìm thấy tài liệu.')}>
        <Back />
      </Empty>
    ) : (
      <ErrorState
        message={error.message}
        onRetry={() => {
          setError(undefined)
          setVersion((v) => v + 1)
        }}
      />
    )
  }
  if (!doc) return <Loading />

  return (
    <>
      <Back />
      <div className="mt-1 mb-4 flex items-start gap-1">
        <h1 className="min-w-0 text-2xl font-bold break-words">{doc.title}</h1>
        <FavoriteButton favorite={doc.favorite} onClick={() => void toggleFavorite()} />
      </div>
      {/* Màn hình nhỏ: viewer và khung bên cạnh xếp dọc (FR-VIEW-01) */}
      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-4 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <div ref={viewer}>
          {isWord(doc) && (doc.status === 'UPLOADED' || doc.status === 'PROCESSING') ? (
            <Loading label={t('Đang chuyển file Word sang PDF để xem…')} />
          ) : (
            <PdfViewer key={String(doc.ocr)} documentId={id} page={page} onPage={goTo} highlight={source} />
          )}
        </div>
        <aside className="space-y-4">
          <section className="rounded-lg border border-slate-200 bg-surface p-4 text-sm">
            <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2">
              {[
                [t('Danh mục'), doc.category?.name ?? t('Chưa phân loại')],
                [t('Định dạng'), isWord(doc) ? `Word (.${extension(doc)})` : doc.ocr ? t('PDF scan') : 'PDF'],
                [t('Số trang'), doc.pageCount === null ? '—' : t('{n} trang', { n: doc.pageCount })],
                [t('Dung lượng'), formatSize(doc.sizeBytes)],
                [t('Ngày tải'), new Date(doc.createdAt).toLocaleDateString(locale())],
                [t('Trạng thái'), t(STATUS_LABELS[doc.status])],
              ].map(([name, value]) => (
                <div key={name} className="contents">
                  <dt className="text-slate-500">{name}</dt>
                  <dd className="break-words">{value}</dd>
                </div>
              ))}
              {doc.tags.length > 0 && (
                <div className="contents">
                  <dt className="text-slate-500">{t('Tag')}</dt>
                  <dd className="flex min-w-0 flex-wrap gap-1">
                    {doc.tags.map((t) => (
                      <Link
                        key={t.id}
                        to={`/documents?tagId=${t.id}`}
                        className="rounded-full bg-slate-100 px-2 py-0.5 break-all text-slate-700 hover:bg-slate-200"
                      >
                        {t.name}
                      </Link>
                    ))}
                  </dd>
                </div>
              )}
            </dl>
            {doc.status === 'FAILED' && doc.errorMessage && (
              <p className="notice-error mt-3 mb-0">{serverText(doc.errorMessage)}</p>
            )}
            {doc.ocr && (
              <p className="mt-3 text-slate-600">
                {t('Chữ do máy nhận dạng từ bản scan nên có thể sai vài chỗ. Hãy đối chiếu với hình trên trang.')}
              </p>
            )}
            <div className="mt-3 flex flex-wrap gap-2">
              <button type="button" className="btn-primary gap-2" onClick={() => void download(true)}>
                <Download className="size-4" aria-hidden />
                {isWord(doc)
                  ? t('Tải về ({type})', { type: `.${extension(doc)}` })
                  : t('Tải về ({type})', { type: 'PDF' })}
              </button>
              {(isWord(doc) || doc.ocr) && doc.status === 'READY' && (
                <button type="button" className="btn-secondary gap-2" onClick={() => void download(false)}>
                  <Download className="size-4" aria-hidden />
                  {doc.ocr ? t('Tải bản có chữ') : t('Tải bản PDF')}
                </button>
              )}
            </div>
          </section>
          <section className="rounded-lg border border-slate-200 bg-surface p-4">
            {doc.status === 'READY' ? (
              <AiTabs documentId={id} title={doc.title} onPage={showPage} />
            ) : (
              <p className="text-sm text-slate-500">
                {t('Tóm tắt và hỏi đáp dùng được khi tài liệu ở trạng thái Sẵn sàng.')}
              </p>
            )}
          </section>
        </aside>
      </div>
    </>
  )
}
