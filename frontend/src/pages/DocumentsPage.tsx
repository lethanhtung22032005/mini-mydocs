import { FileText, FolderInput, Pencil, RefreshCw, Star, TagIcon, Trash2 } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { categoryColor } from '../documents/categoryColor'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import { Empty, ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { FavoriteButton } from '../documents/FavoriteButton'
import { formatSize, STATUS_LABELS, type Category, type Doc, type Status, type Tag } from '../documents/types'
import { UploadPanel } from '../documents/UploadPanel'
import { useUploads } from '../documents/uploads'
import { useCategories, useDocuments, useTags } from '../documents/useDocuments'
import { locale, msg, useT } from '../i18n/i18n'
import { serverText } from '../i18n/serverText'

const PAGE_SIZE = 12
const DEFAULT_SORT = 'createdAt,desc'
const SEARCH_DELAY = 300
// Giới hạn của máy chủ
const MAX_TAGS = 10
const MAX_TAG_NAME = 30

const SORTS = [
  [DEFAULT_SORT, msg('Mới nhất')],
  ['createdAt,asc', msg('Cũ nhất')],
  ['title,asc', msg('Tên A → Z')],
  ['title,desc', msg('Tên Z → A')],
  ['sizeBytes,desc', msg('Dung lượng lớn nhất')],
] as const

const STATUS_STYLES: Record<Status, string> = {
  UPLOADED: 'bg-slate-100 text-slate-700',
  PROCESSING: 'bg-amber-100 text-amber-800',
  READY: 'bg-ok-soft text-ok',
  FAILED: 'bg-red-100 text-red-800',
}

type Action = { kind: 'rename' | 'category' | 'tags' | 'delete'; doc: Doc }

const control = 'rounded-lg border border-slate-300 bg-surface px-3 py-2'

export function DocumentsPage() {
  const t = useT()
  const [params, setParams] = useSearchParams()
  // URL do người dùng sửa được: giá trị lạ thì bỏ qua, không gửi lên để nhận 400
  const read = (name: string, valid: (value: string) => boolean, fallback = '') => {
    const value = params.get(name)
    return value !== null && valid(value) ? value : fallback
  }
  const q = (params.get('q') ?? '').slice(0, 255)
  const categoryId = read('categoryId', (v) => v === 'none' || /^\d{1,18}$/.test(v))
  const status = read('status', (v) => Object.hasOwn(STATUS_LABELS, v))
  const tagId = read('tagId', (v) => /^\d{1,18}$/.test(v))
  const favorite = read('favorite', (v) => v === 'true')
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
  const [sentQ, setSentQ] = useState<string | null>(null)
  if (q !== seenQ) {
    setSeenQ(q) // URL đổi từ bên ngoài (bấm menu, nút quay lại) thì ô tìm kiếm đổi theo
    // URL đổi do chính ô này gửi thì thôi: người dùng có thể đã gõ tiếp
    if (q !== sentQ) setText(q)
    setSentQ(null)
  }
  useEffect(() => {
    if (text === q) return
    const timer = setTimeout(() => {
      setSentQ(text)
      update({ q: text })
    }, SEARCH_DELAY)
    return () => clearTimeout(timer)
  }, [text, q, update])

  const { data, filter, error, reload, patch } = useDocuments({
    page,
    size: PAGE_SIZE,
    sort,
    q: q || undefined,
    categoryId: categoryId || undefined,
    status: status || undefined,
    tagId: tagId || undefined,
    favorite: favorite || undefined,
  })
  const categories = useCategories()
  const { tags, reload: reloadTags } = useTags()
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
      if (started?.kind === 'tags' || started?.kind === 'delete') reloadTags()
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  /** Nút bấm thẳng trên dòng: bấm đúp chỉ gửi một lần. */
  const sending = useRef(new Set<string>())
  async function once(key: string, request: () => Promise<unknown>, done: string) {
    if (sending.current.has(key)) return
    sending.current.add(key)
    await run(request, done)
    sending.current.delete(key)
  }
  const reprocess = (id: number) =>
    once(`reprocess-${id}`, () => api.post(`/documents/${id}/reprocess`), t('Đang xử lý lại tài liệu.'))
  const toggleFavorite = (doc: Doc) =>
    once(
      `favorite-${doc.id}`,
      async () => {
        await api.patch(`/documents/${doc.id}`, { favorite: !doc.favorite })
        patch(doc.id, { favorite: !doc.favorite })
      },
      doc.favorite ? t('Đã bỏ khỏi yêu thích.') : t('Đã thêm vào yêu thích.'),
    )

  const filtered = !!(filter?.q || filter?.categoryId || filter?.status || filter?.tagId || filter?.favorite)

  return (
    <>
      <h1 className="text-2xl font-bold">{t('Tài liệu của tôi')}</h1>
      <p className="mb-4 text-slate-600">{t('Quản lý, phân loại và xử lý tài liệu PDF và Word của bạn.')}</p>

      <UploadPanel categories={categories} />

      <div className="mb-4 flex flex-wrap gap-2">
        <input
          type="search"
          aria-label={t('Tìm theo tiêu đề')}
          placeholder={t('Tìm theo tiêu đề…')}
          value={text}
          maxLength={255}
          onChange={(e) => setText(e.target.value)}
          className={`${control} min-w-48 flex-1 sm:min-w-36`}
        />
        <select
          aria-label={t('Danh mục')}
          value={categoryId}
          onChange={(e) => update({ categoryId: e.target.value })}
          className={control}
        >
          <option value="">{t('Mọi danh mục')}</option>
          <option value="none">{t('Chưa phân loại')}</option>
          {categories.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
        <select
          aria-label={t('Trạng thái')}
          value={status}
          onChange={(e) => update({ status: e.target.value })}
          className={control}
        >
          <option value="">{t('Mọi trạng thái')}</option>
          {Object.entries(STATUS_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {t(label)}
            </option>
          ))}
        </select>
        <select
          aria-label={t('Tag')}
          value={tagId}
          onChange={(e) => update({ tagId: e.target.value })}
          className={`${control} max-w-32`}
        >
          <option value="">{t('Mọi tag')}</option>
          {/* tag vừa mất (hoặc danh sách chưa tải xong) thì vẫn cho thấy là đang lọc */}
          {tagId && !tags.some((t) => String(t.id) === tagId) && <option value={tagId}>{t('Tag đang lọc')}</option>}
          {tags.map((t) => (
            <option key={t.id} value={t.id}>
              {t.name} ({t.documentCount})
            </option>
          ))}
        </select>
        <button
          type="button"
          aria-pressed={!!favorite}
          onClick={() => update({ favorite: favorite ? '' : 'true' })}
          className={`${control} inline-flex cursor-pointer items-center gap-1.5 ${favorite ? 'border-primary font-medium text-link' : ''}`}
        >
          <Star className={`size-4 ${favorite ? 'fill-amber-400 text-amber-500' : ''}`} aria-hidden />
          {t('Yêu thích')}
        </button>
        <select
          aria-label={t('Sắp xếp')}
          value={sort}
          onChange={(e) => update({ sort: e.target.value })}
          className={control}
        >
          {SORTS.map(([value, label]) => (
            <option key={value} value={value}>
              {t(label)}
            </option>
          ))}
        </select>
      </div>

      {error ? (
        <ErrorState message={error} onRetry={reload} />
      ) : !data ? (
        <Loading />
      ) : data.totalItems === 0 ? (
        <Empty title={filtered ? t('Không có tài liệu khớp bộ lọc.') : t('Bạn chưa có tài liệu nào.')}>
          {filtered && (
            <button
              type="button"
              className="btn-primary"
              onClick={() => update({ q: '', categoryId: '', status: '', tagId: '', favorite: '' })}
            >
              {t('Xóa bộ lọc')}
            </button>
          )}
        </Empty>
      ) : (
        <div className="rounded-lg border border-slate-200 bg-surface">
          {/* Màn hình nhỏ: mỗi dòng thành một thẻ, không cuộn ngang */}
          <table className="w-full text-left text-sm">
            <thead className="hidden bg-slate-50 text-slate-600 md:table-header-group">
              <tr>
                {[
                  t('Tiêu đề'),
                  t('Danh mục'),
                  t('Số trang'),
                  t('Dung lượng'),
                  t('Trạng thái'),
                  t('Ngày tải'),
                  t('Thao tác'),
                ].map((h) => (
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
                      <FileText className="size-5 shrink-0 text-docs" aria-hidden />
                      <Link to={`/documents/${doc.id}`} className="hover:text-link hover:underline">
                        {doc.title}
                      </Link>
                      <FavoriteButton favorite={doc.favorite} onClick={() => void toggleFavorite(doc)} />
                    </span>
                    {doc.tags.length > 0 && (
                      <span className="mt-1 flex flex-wrap gap-1">
                        {doc.tags.map((tag) => (
                          <button
                            key={tag.id}
                            type="button"
                            aria-label={t('Lọc theo tag {name}', { name: tag.name })}
                            onClick={() => update({ tagId: String(tag.id) })}
                            className="cursor-pointer rounded-full bg-slate-100 px-2 py-0.5 text-xs text-slate-700 hover:bg-slate-200"
                          >
                            {' '}
                            {tag.name}
                          </button>
                        ))}
                      </span>
                    )}
                    {doc.status === 'FAILED' && doc.errorMessage && (
                      <p className="mt-1 text-red-700">{serverText(doc.errorMessage)}</p>
                    )}
                  </td>
                  <td className="px-3 py-1">
                    <CategoryBadge category={doc.category} />
                  </td>
                  <td className="px-3 py-1 xl:whitespace-nowrap">
                    {doc.pageCount === null ? '—' : t('{n} trang', { n: doc.pageCount })}
                  </td>
                  <td className="px-3 py-1 xl:whitespace-nowrap">{formatSize(doc.sizeBytes)}</td>
                  <td className="px-3 py-1">
                    <span className={`rounded-full px-2 py-1 whitespace-nowrap ${STATUS_STYLES[doc.status]}`}>
                      {t(STATUS_LABELS[doc.status])}
                    </span>
                  </td>
                  <td className="px-3 py-1 text-slate-600">{new Date(doc.createdAt).toLocaleDateString(locale())}</td>
                  <td className="w-full px-2 py-1 whitespace-nowrap md:w-auto">
                    <IconButton label={t('Đổi tên')} icon={Pencil} onClick={() => setAction({ kind: 'rename', doc })} />
                    <IconButton
                      label={t('Đổi danh mục')}
                      icon={FolderInput}
                      onClick={() => setAction({ kind: 'category', doc })}
                    />
                    <IconButton label={t('Gắn tag')} icon={TagIcon} onClick={() => setAction({ kind: 'tags', doc })} />
                    {(doc.status === 'READY' || doc.status === 'FAILED') && (
                      <IconButton label={t('Xử lý lại')} icon={RefreshCw} onClick={() => void reprocess(doc.id)} />
                    )}
                    <IconButton label={t('Xóa')} icon={Trash2} onClick={() => setAction({ kind: 'delete', doc })} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 p-3 text-sm">
            <p>
              {t('Hiển thị {from}–{to} trên {total} tài liệu', {
                from: data.page * data.size + 1,
                to: data.page * data.size + data.items.length,
                total: data.totalItems,
              })}
            </p>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => update({ page: String(page - 1) })}
                className={`${control} cursor-pointer disabled:cursor-default disabled:opacity-40`}
              >
                {t('Trang trước')}
              </button>
              <button
                type="button"
                disabled={page + 1 >= data.totalPages}
                onClick={() => update({ page: String(page + 1) })}
                className={`${control} cursor-pointer disabled:cursor-default disabled:opacity-40`}
              >
                {t('Trang sau')}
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
          tags={tags}
          run={run}
          patch={patch}
          onClose={close}
        />
      )}
    </>
  )
}

function CategoryBadge({ category }: { category: Category | null }) {
  const t = useT()
  if (!category) return <span className="text-slate-500">{t('Chưa phân loại')}</span>
  return (
    <span className="inline-flex items-center gap-1.5">
      <span aria-hidden className="bg-category size-2.5 rounded-full" style={categoryColor(category.color)} />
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
  tags: Tag[]
  run: (request: () => Promise<unknown>, done: string) => Promise<void>
  patch: (id: number, changes: Partial<Doc>) => void
  onClose: () => void
}

function DocumentDialog({ action: { kind, doc }, categories, tags, run, patch, onClose }: DialogProps) {
  if (kind === 'tags') return <TagDialog doc={doc} tags={tags} run={run} patch={patch} onClose={onClose} />
  return <EditDialog action={{ kind, doc }} categories={categories} run={run} onClose={onClose} />
}

function EditDialog({ action: { kind, doc }, categories, run, onClose }: Omit<DialogProps, 'tags' | 'patch'>) {
  const t = useT()
  const [title, setTitle] = useState(doc.title)
  const [category, setCategory] = useState(String(doc.category?.id ?? ''))
  const [titleError, setTitleError] = useState('')
  const url = `/documents/${doc.id}`

  if (kind === 'delete') {
    return (
      <Dialog
        title={t('Xóa tài liệu?')}
        confirmLabel={t('Xóa tài liệu')}
        onClose={onClose}
        onConfirm={() => run(() => api.delete(url), t('Đã xóa tài liệu.'))}
      >
        <p className="break-words">
          {t('“{title}” cùng bản tóm tắt và lịch sử hỏi đáp sẽ bị xóa vĩnh viễn, không khôi phục được.', {
            title: doc.title,
          })}
        </p>
      </Dialog>
    )
  }
  if (kind === 'rename') {
    return (
      <Dialog
        title={t('Đổi tên tài liệu')}
        confirmLabel={t('Lưu')}
        onClose={onClose}
        onConfirm={async () => {
          if (!title.trim()) return setTitleError(t('Tiêu đề không được để trống'))
          await run(() => api.patch(url, { title }), t('Đã đổi tên tài liệu.'))
        }}
      >
        <Field
          label={t('Tiêu đề')}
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
      title={t('Đổi danh mục')}
      confirmLabel={t('Lưu')}
      onClose={onClose}
      onConfirm={() =>
        run(() => api.patch(url, { categoryId: category ? Number(category) : null }), t('Đã đổi danh mục.'))
      }
    >
      <label className="block text-sm font-medium">
        {t('Danh mục mới')}
        <select value={category} onChange={(e) => setCategory(e.target.value)} className={`${control} mt-1 w-full`}>
          <option value="">{t('Chưa phân loại')}</option>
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

const splitTags = (text: string) =>
  text
    .normalize('NFC') // máy chủ đếm độ dài sau khi ghép dấu
    .split(',')
    .map((name) => name.trim())
    .filter(Boolean)

function TagDialog({
  doc,
  tags,
  run,
  patch,
  onClose,
}: { doc: Doc } & Pick<DialogProps, 'tags' | 'run' | 'patch' | 'onClose'>) {
  const t = useT()
  const [text, setText] = useState(doc.tags.map((t) => t.name).join(', '))
  const [error, setError] = useState('')
  const input = useRef<HTMLInputElement>(null)
  const names = splitTags(text)
  const chosen = new Set(names.map((name) => name.toLowerCase()))
  const rest = tags.filter((t) => !chosen.has(t.name.toLowerCase()))
  return (
    <Dialog
      title={t('Gắn tag')}
      confirmLabel={t('Lưu')}
      onClose={onClose}
      onConfirm={async () => {
        if (names.length > MAX_TAGS) return setError(t('Mỗi tài liệu có tối đa {n} tag.', { n: MAX_TAGS }))
        if (names.some((name) => [...name].length > MAX_TAG_NAME)) {
          return setError(t('Mỗi tag dài tối đa {n} ký tự.', { n: MAX_TAG_NAME }))
        }
        await run(async () => {
          const { data } = await api.patch<Doc>(`/documents/${doc.id}`, { tags: names })
          // mở lại hộp thoại trước khi danh sách tải lại mà còn tag cũ thì lần Lưu sau sẽ xóa tag vừa thêm
          patch(doc.id, { tags: data.tags })
        }, t('Đã cập nhật tag.'))
      }}
    >
      <Field
        ref={input}
        label={t('Tag')}
        hint={t('Cách nhau bằng dấu phẩy, ví dụ: Java, thi cuối kỳ. Để trống là bỏ hết tag.')}
        value={text}
        onChange={(e) => {
          setText(e.target.value)
          setError('')
        }}
        error={error}
      />
      {rest.length > 0 && (
        <div className="flex max-h-32 flex-wrap gap-1 overflow-y-auto">
          {rest.map((tag) => (
            <button
              key={tag.id}
              type="button"
              aria-label={t('Thêm tag {name}', { name: tag.name })}
              onClick={() => {
                setText([...names, tag.name].join(', '))
                setError('')
                input.current?.focus() // nút vừa bấm biến mất
              }}
              className="cursor-pointer rounded-full bg-slate-100 px-2.5 py-1 text-sm text-slate-700 hover:bg-slate-200"
            >
              + {tag.name}
            </button>
          ))}
        </div>
      )}
    </Dialog>
  )
}
