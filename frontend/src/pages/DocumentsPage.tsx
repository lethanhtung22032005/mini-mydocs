import { FileText, FolderInput, Pencil, RefreshCw, Trash2 } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import { Empty, ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { formatSize, STATUS_LABELS, type Category, type Doc, type Status } from '../documents/types'
import { UploadPanel } from '../documents/UploadPanel'
import { useUploads } from '../documents/uploads'
import { useCategories, useDocuments } from '../documents/useDocuments'

const PAGE_SIZE = 12
const DEFAULT_SORT = 'createdAt,desc'
const SEARCH_DELAY = 300

const SORTS = [
  [DEFAULT_SORT, 'Mới nhất'],
  ['createdAt,asc', 'Cũ nhất'],
  ['title,asc', 'Tên A → Z'],
  ['title,desc', 'Tên Z → A'],
  ['sizeBytes,desc', 'Dung lượng lớn nhất'],
]

const STATUS_STYLES: Record<Status, string> = {
  UPLOADED: 'bg-slate-100 text-slate-700',
  PROCESSING: 'bg-amber-100 text-amber-800',
  READY: 'bg-indigo-100 text-indigo-800',
  FAILED: 'bg-red-100 text-red-800',
}

type Action = { kind: 'rename' | 'category' | 'delete'; doc: Doc }

const control = 'rounded-lg border border-slate-300 bg-white px-3 py-2'

export function DocumentsPage() {
  const [params, setParams] = useSearchParams()
  // URL do người dùng sửa được: giá trị lạ thì bỏ qua, không gửi lên để nhận 400
  const read = (name: string, valid: (value: string) => boolean, fallback = '') => {
    const value = params.get(name)
    return value !== null && valid(value) ? value : fallback
  }
  const q = (params.get('q') ?? '').slice(0, 255)
  const categoryId = read('categoryId', (v) => v === 'none' || /^\d{1,18}$/.test(v))
  const status = read('status', (v) => Object.hasOwn(STATUS_LABELS, v))
  const sort = read('sort', (v) => SORTS.some(([value]) => value === v), DEFAULT_SORT)
  const page = Number(read('page', (v) => /^\d{1,6}$/.test(v), '0'))

  /** Đổi bộ lọc thì về trang đầu. */
  const update = useCallback(
    (changes: Record<string, string>) =>
      setParams(
        (current) => {
          const next = new URLSearchParams(current)
          next.delete('page')
          for (const [name, value] of Object.entries(changes)) {
            if (value) next.set(name, value)
            else next.delete(name)
          }
          return next
        },
        { replace: true },
      ),
    [setParams],
  )

  const [text, setText] = useState(q)
  const [seenQ, setSeenQ] = useState(q)
  if (q !== seenQ) {
    setSeenQ(q) // URL đổi từ bên ngoài (bấm menu, nút quay lại) thì ô tìm kiếm đổi theo
    setText(q)
  }
  useEffect(() => {
    if (text === q) return
    const timer = setTimeout(() => update({ q: text }), SEARCH_DELAY)
    return () => clearTimeout(timer)
  }, [text, q, update])

  const { data, filter, error, reload } = useDocuments({
    page,
    size: PAGE_SIZE,
    sort,
    q: q || undefined,
    categoryId: categoryId || undefined,
    status: status || undefined,
  })
  const categories = useCategories()
  const { completed } = useUploads()
  const seenCompleted = useRef(completed)
  useEffect(() => {
    if (completed === seenCompleted.current) return
    seenCompleted.current = completed
    reload()
  }, [completed, reload])
  const toast = useToast()
  const [action, setAction] = useState<Action | null>(null)
  const close = useCallback(() => setAction(null), [])

  // Trang đang xem không còn mục nào (vừa xóa dòng cuối, hoặc URL quá xa) thì lùi về trang cuối
  const lastPage = data && data.items.length === 0 && data.totalItems > 0 ? data.totalPages - 1 : null
  useEffect(() => {
    if (lastPage !== null && lastPage !== page) update({ page: String(lastPage) })
  }, [lastPage, page, update])

  /** Gọi API rồi tải lại; lỗi thì giữ hộp thoại để thử lại. */
  async function run(request: () => Promise<unknown>, done: string) {
    const started = action
    try {
      await request()
      toast(done)
      // Người dùng có thể đã đóng và mở hộp thoại của tài liệu khác trong lúc chờ
      setAction((current) => (current === started ? null : current))
      reload()
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const reprocessing = useRef(new Set<number>())
  async function reprocess(id: number) {
    if (reprocessing.current.has(id)) return
    reprocessing.current.add(id)
    await run(() => api.post(`/documents/${id}/reprocess`), 'Đang xử lý lại tài liệu.')
    reprocessing.current.delete(id)
  }

  const filtered = !!(filter?.q || filter?.categoryId || filter?.status)

  return (
    <>
      <h1 className="text-2xl font-bold">Tài liệu của tôi</h1>
      <p className="mb-4 text-slate-600">Quản lý, phân loại và xử lý tài liệu PDF và Word của bạn.</p>

      <UploadPanel categories={categories} />

      <div className="mb-4 flex flex-wrap gap-2">
        <input
          type="search"
          aria-label="Tìm theo tiêu đề"
          placeholder="Tìm theo tiêu đề…"
          value={text}
          maxLength={255}
          onChange={(e) => setText(e.target.value)}
          className={`${control} min-w-48 flex-1`}
        />
        <select
          aria-label="Danh mục"
          value={categoryId}
          onChange={(e) => update({ categoryId: e.target.value })}
          className={control}
        >
          <option value="">Mọi danh mục</option>
          <option value="none">Chưa phân loại</option>
          {categories.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
        <select
          aria-label="Trạng thái"
          value={status}
          onChange={(e) => update({ status: e.target.value })}
          className={control}
        >
          <option value="">Mọi trạng thái</option>
          {Object.entries(STATUS_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <select
          aria-label="Sắp xếp"
          value={sort}
          onChange={(e) => update({ sort: e.target.value })}
          className={control}
        >
          {SORTS.map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </div>

      {error ? (
        <ErrorState message={error} onRetry={reload} />
      ) : !data ? (
        <Loading />
      ) : data.totalItems === 0 ? (
        <Empty title={filtered ? 'Không có tài liệu khớp bộ lọc.' : 'Bạn chưa có tài liệu nào.'}>
          {filtered && (
            <button type="button" className="btn-primary" onClick={() => update({ q: '', categoryId: '', status: '' })}>
              Xóa bộ lọc
            </button>
          )}
        </Empty>
      ) : (
        <div className="rounded-lg border border-slate-200 bg-white">
          {/* Màn hình nhỏ: mỗi dòng thành một thẻ, không cuộn ngang */}
          <table className="w-full text-left text-sm">
            <thead className="hidden bg-slate-50 text-slate-600 md:table-header-group">
              <tr>
                {['Tiêu đề', 'Danh mục', 'Số trang', 'Dung lượng', 'Trạng thái', 'Ngày tải', 'Thao tác'].map((h) => (
                  <th key={h} className="px-3 py-3 font-semibold">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data.items.map((doc) => (
                <tr key={doc.id} className="flex flex-wrap items-center border-t border-slate-200 py-2 md:table-row">
                  <td className="w-full px-3 py-1 md:w-auto md:py-3">
                    <span className="flex items-center gap-2 font-medium break-all">
                      <FileText className="size-5 shrink-0 text-primary" aria-hidden />
                      <Link to={`/documents/${doc.id}`} className="hover:text-primary hover:underline">
                        {doc.title}
                      </Link>
                    </span>
                    {doc.status === 'FAILED' && doc.errorMessage && (
                      <p className="mt-1 text-red-700">{doc.errorMessage}</p>
                    )}
                  </td>
                  <td className="px-3 py-1">
                    <CategoryBadge category={doc.category} />
                  </td>
                  <td className="px-3 py-1">{doc.pageCount === null ? '—' : `${doc.pageCount} trang`}</td>
                  <td className="px-3 py-1">{formatSize(doc.sizeBytes)}</td>
                  <td className="px-3 py-1">
                    <span className={`rounded-full px-2 py-1 whitespace-nowrap ${STATUS_STYLES[doc.status]}`}>
                      {STATUS_LABELS[doc.status]}
                    </span>
                  </td>
                  <td className="px-3 py-1 text-slate-600">{new Date(doc.createdAt).toLocaleDateString('vi-VN')}</td>
                  <td className="w-full px-2 py-1 whitespace-nowrap md:w-auto">
                    <IconButton label="Đổi tên" icon={Pencil} onClick={() => setAction({ kind: 'rename', doc })} />
                    <IconButton
                      label="Đổi danh mục"
                      icon={FolderInput}
                      onClick={() => setAction({ kind: 'category', doc })}
                    />
                    {(doc.status === 'READY' || doc.status === 'FAILED') && (
                      <IconButton label="Xử lý lại" icon={RefreshCw} onClick={() => void reprocess(doc.id)} />
                    )}
                    <IconButton label="Xóa" icon={Trash2} onClick={() => setAction({ kind: 'delete', doc })} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 p-3 text-sm">
            <p>
              Hiển thị {data.page * data.size + 1}–{data.page * data.size + data.items.length} trên {data.totalItems}{' '}
              tài liệu
            </p>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => update({ page: String(page - 1) })}
                className={`${control} cursor-pointer disabled:cursor-default disabled:opacity-40`}
              >
                Trang trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= data.totalPages}
                onClick={() => update({ page: String(page + 1) })}
                className={`${control} cursor-pointer disabled:cursor-default disabled:opacity-40`}
              >
                Trang sau
              </button>
            </div>
          </div>
        </div>
      )}

      {action && (
        <DocumentDialog
          key={`${action.kind}-${action.doc.id}`}
          action={action}
          categories={categories}
          run={run}
          onClose={close}
        />
      )}
    </>
  )
}

function CategoryBadge({ category }: { category: Category | null }) {
  if (!category) return <span className="text-slate-500">Chưa phân loại</span>
  return (
    <span className="inline-flex items-center gap-1.5">
      <span aria-hidden className="size-2.5 rounded-full" style={{ background: category.color }} />
      {category.name}
    </span>
  )
}

function IconButton({ label, icon: Icon, onClick }: { label: string; icon: typeof Pencil; onClick: () => void }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className="cursor-pointer rounded p-2 text-slate-600 hover:bg-slate-100"
    >
      <Icon className="size-4" aria-hidden />
    </button>
  )
}

type DialogProps = {
  action: Action
  categories: Category[]
  run: (request: () => Promise<unknown>, done: string) => Promise<void>
  onClose: () => void
}

function DocumentDialog({ action: { kind, doc }, categories, run, onClose }: DialogProps) {
  const [title, setTitle] = useState(doc.title)
  const [category, setCategory] = useState(String(doc.category?.id ?? ''))
  const [titleError, setTitleError] = useState('')
  const url = `/documents/${doc.id}`

  if (kind === 'delete') {
    return (
      <Dialog
        title="Xóa tài liệu?"
        confirmLabel="Xóa tài liệu"
        onClose={onClose}
        onConfirm={() => run(() => api.delete(url), 'Đã xóa tài liệu.')}
      >
        <p className="break-words">
          “{doc.title}” cùng bản tóm tắt và lịch sử hỏi đáp sẽ bị xóa vĩnh viễn, không khôi phục được.
        </p>
      </Dialog>
    )
  }
  if (kind === 'rename') {
    return (
      <Dialog
        title="Đổi tên tài liệu"
        confirmLabel="Lưu"
        onClose={onClose}
        onConfirm={async () => {
          if (!title.trim()) return setTitleError('Tiêu đề không được để trống')
          await run(() => api.patch(url, { title }), 'Đã đổi tên tài liệu.')
        }}
      >
        <Field
          label="Tiêu đề"
          value={title}
          maxLength={255}
          onChange={(e) => setTitle(e.target.value)}
          error={titleError}
        />
      </Dialog>
    )
  }
  return (
    <Dialog
      title="Đổi danh mục"
      confirmLabel="Lưu"
      onClose={onClose}
      onConfirm={() =>
        run(() => api.patch(url, { categoryId: category ? Number(category) : null }), 'Đã đổi danh mục.')
      }
    >
      <label className="block text-sm font-medium">
        Danh mục mới
        <select value={category} onChange={(e) => setCategory(e.target.value)} className={`${control} mt-1 w-full`}>
          <option value="">Chưa phân loại</option>
          {categories.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
      </label>
    </Dialog>
  )
}
