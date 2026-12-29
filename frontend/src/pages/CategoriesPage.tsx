import { Folder, Pencil, Plus, Trash2 } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import { ErrorState, Loading } from '../components/states'
import { categoryColor } from '../documents/categoryColor'
import { useToast } from '../components/toast'
import { msg, useT } from '../i18n/i18n'

type Category = { id: number; name: string; color: string; documentCount: number }
type List = { items: Category[]; uncategorizedCount: number }
type Action = { kind: 'create' } | { kind: 'edit' | 'delete'; category: Category }

/** Bảng 10 màu của FR-CAT-01. */
const COLORS = [
  ['#4F46E5', msg('Chàm')],
  ['#2563EB', msg('Xanh dương')],
  ['#0891B2', msg('Xanh lơ')],
  ['#059669', msg('Xanh lá')],
  ['#65A30D', msg('Xanh mạ')],
  ['#CA8A04', msg('Vàng')],
  ['#EA580C', msg('Cam')],
  ['#DC2626', msg('Đỏ')],
  ['#DB2777', msg('Hồng')],
  ['#64748B', msg('Xám')],
] as const

export function CategoriesPage() {
  const t = useT()
  const [data, setData] = useState<List>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)
  const [action, setAction] = useState<Action | null>(null)
  const toast = useToast()
  const close = useCallback(() => setAction(null), [])
  const reload = useCallback(() => {
    setError('')
    setVersion((v) => v + 1)
  }, [])

  useEffect(() => {
    let current = true
    api.get<List>('/categories').then(
      (response) => current && setData(response.data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  async function run(request: () => Promise<unknown>, done: string) {
    const started = action
    try {
      await request()
      toast(done)
      setAction((current) => (current === started ? null : current))
      reload()
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  return (
    <>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold">{t('Danh mục')}</h1>
          <p className="text-slate-600">{t('Sắp xếp tài liệu theo nhóm, tối đa 50 danh mục.')}</p>
        </div>
        <button type="button" className="btn-primary gap-2" onClick={() => setAction({ kind: 'create' })}>
          <Plus className="size-4" aria-hidden />
          {t('Thêm danh mục')}
        </button>
      </div>

      {error ? (
        <ErrorState message={error} onRetry={reload} />
      ) : !data ? (
        <Loading />
      ) : (
        <ul className="grid grid-cols-[minmax(0,1fr)] gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {data.items.map((category) => (
            <li key={category.id} className="rounded-lg border border-slate-200 bg-surface p-4">
              <Link to={`/documents?categoryId=${category.id}`} className="flex items-center gap-3">
                <Folder className="text-category size-6 shrink-0" style={categoryColor(category.color)} aria-hidden />
                <span className="min-w-0 flex-1 font-semibold break-words">{category.name}</span>
              </Link>
              <div className="mt-2 flex items-center justify-between text-sm text-slate-600">
                <span>{t('{n} tài liệu', { n: category.documentCount })}</span>
                <span>
                  <button
                    type="button"
                    aria-label={t('Sửa danh mục {name}', { name: category.name })}
                    title={t('Sửa')}
                    className="cursor-pointer rounded p-2 hover:bg-slate-100"
                    onClick={() => setAction({ kind: 'edit', category })}
                  >
                    <Pencil className="size-4" aria-hidden />
                  </button>
                  <button
                    type="button"
                    aria-label={t('Xóa danh mục {name}', { name: category.name })}
                    title={t('Xóa')}
                    className="cursor-pointer rounded p-2 hover:bg-slate-100"
                    onClick={() => setAction({ kind: 'delete', category })}
                  >
                    <Trash2 className="size-4" aria-hidden />
                  </button>
                </span>
              </div>
            </li>
          ))}
          <li className="rounded-lg border border-dashed border-slate-300 bg-surface p-4">
            <Link to="/documents?categoryId=none" className="flex items-center gap-3">
              <Folder className="size-6 text-slate-400" aria-hidden />
              <span className="font-semibold">{t('Chưa phân loại')}</span>
            </Link>
            <p className="mt-2 py-2 text-sm text-slate-600">{t('{n} tài liệu', { n: data.uncategorizedCount })}</p>
          </li>
        </ul>
      )}

      {action && (
        <CategoryDialog
          key={action.kind === 'create' ? 'create' : `${action.kind}-${action.category.id}`}
          action={action}
          run={run}
          onClose={close}
        />
      )}
    </>
  )
}

type DialogProps = {
  action: Action
  run: (request: () => Promise<unknown>, done: string) => Promise<void>
  onClose: () => void
}

function CategoryDialog({ action, run, onClose }: DialogProps) {
  const t = useT()
  const editing = action.kind === 'create' ? undefined : action.category
  const [name, setName] = useState(editing?.name ?? '')
  const [color, setColor] = useState<string>(editing?.color ?? COLORS[0][0])
  const [error, setError] = useState('')

  if (action.kind === 'delete') {
    const { id, name, documentCount } = action.category
    return (
      <Dialog
        title={t('Xóa danh mục?')}
        confirmLabel={t('Xóa danh mục')}
        onClose={onClose}
        onConfirm={() => run(() => api.delete(`/categories/${id}`), t('Đã xóa danh mục.'))}
      >
        <p className="break-words">
          {t('Xóa “{name}”. {n} tài liệu sẽ chuyển về “Chưa phân loại”, không bị xóa.', { name, n: documentCount })}
        </p>
      </Dialog>
    )
  }

  return (
    <Dialog
      title={editing ? t('Sửa danh mục') : t('Thêm danh mục')}
      confirmLabel={t('Lưu')}
      onClose={onClose}
      onConfirm={async () => {
        if (!name.trim()) return setError(t('Vui lòng nhập tên danh mục'))
        const body = { name: name.trim(), color }
        await (editing
          ? run(() => api.put(`/categories/${editing.id}`, body), t('Đã lưu danh mục.'))
          : run(() => api.post('/categories', body), t('Đã tạo danh mục.')))
      }}
    >
      <Field
        label={t('Tên danh mục')}
        value={name}
        maxLength={50}
        onChange={(e) => setName(e.target.value)}
        error={error}
      />
      <fieldset>
        <legend className="mb-1 text-sm font-medium">{t('Màu')}</legend>
        <div className="flex flex-wrap gap-2">
          {COLORS.map(([value, label]) => (
            <label key={value} title={t(label)} className="cursor-pointer">
              <input
                type="radio"
                name="color"
                value={value}
                aria-label={t(label)}
                checked={color.toUpperCase() === value}
                onChange={() => setColor(value)}
                className="peer sr-only"
              />
              <span
                aria-hidden
                style={{ background: value }}
                className="block size-8 rounded-full ring-offset-2 ring-offset-surface peer-checked:ring-2 peer-checked:ring-slate-900 peer-focus-visible:ring-2 peer-focus-visible:ring-primary"
              />
            </label>
          ))}
        </div>
      </fieldset>
    </Dialog>
  )
}
