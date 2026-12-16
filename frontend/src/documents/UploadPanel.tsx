import { FileUp } from 'lucide-react'
import { useRef, useState, type DragEvent } from 'react'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import type { Category } from './types'

const MAX_FILES = 10
const MAX_BYTES = 20 * 1024 * 1024

type Item = {
  id: number
  file: File
  categoryId: string
  progress: number
  state: 'waiting' | 'uploading' | 'done' | 'duplicate' | 'failed'
  message?: string
}

/** Cùng luật với máy chủ (FR-UPL-02, 03); máy chủ vẫn kiểm tra lại. */
async function problem(file: File) {
  const pdf = file.name.toLowerCase().endsWith('.pdf') && (await file.slice(0, 4).text()) === '%PDF'
  if (!pdf) return 'Chỉ nhận file PDF.'
  if (file.size > MAX_BYTES) return 'File vượt quá 20 MB.'
}

export function UploadPanel({ categories, onUploaded }: { categories: Category[]; onUploaded: () => void }) {
  const [items, setItems] = useState<Item[]>([])
  const [categoryId, setCategoryId] = useState('')
  const [notice, setNotice] = useState('')
  const [dragging, setDragging] = useState(false)
  const nextId = useRef(0)
  const queue = useRef(Promise.resolve())

  const change = (id: number, patch: Partial<Item>) =>
    setItems((list) => list.map((item) => (item.id === id ? { ...item, ...patch } : item)))

  async function upload({ id, file, categoryId }: Item, allowDuplicate = false) {
    const invalid = await problem(file)
    if (invalid) return change(id, { state: 'failed', message: invalid })
    change(id, { state: 'uploading', progress: 0, message: undefined })
    const form = new FormData()
    form.append('file', file)
    if (categoryId) form.append('categoryId', categoryId)
    try {
      await api.post('/documents', form, {
        params: allowDuplicate ? { allowDuplicate: true } : undefined,
        onUploadProgress: (e) => change(id, { progress: Math.round((e.loaded / (e.total || file.size || 1)) * 100) }),
      })
      change(id, { state: 'done' })
      onUploaded()
    } catch (e) {
      const { code } = apiError(e)
      if (code === 'DUPLICATE_DOCUMENT') {
        const details = (apiError(e) as { details?: { title?: string } }).details
        change(id, { state: 'duplicate', message: `Tài liệu đã tồn tại: ${details?.title ?? ''}` })
      } else {
        change(id, { state: 'failed', message: errorMessage(e) })
      }
    }
  }

  /** Lần lượt từng file: máy chủ khóa theo người dùng nên gửi song song cũng phải chờ nhau. */
  const enqueue = (item: Item, allowDuplicate?: boolean) => {
    queue.current = queue.current.then(() => upload(item, allowDuplicate))
  }

  function add(files: FileList | File[] | null) {
    const list = Array.from(files ?? [])
    if (!list.length) return
    if (list.length > MAX_FILES) return setNotice(`Mỗi lần chỉ tải tối đa ${MAX_FILES} file.`)
    setNotice('')
    const added = list.map((file): Item => ({ id: nextId.current++, file, categoryId, progress: 0, state: 'waiting' }))
    setItems((current) => [...current.filter((i) => i.state !== 'done'), ...added])
    added.forEach((item) => enqueue(item))
  }

  function drop(event: DragEvent) {
    event.preventDefault()
    setDragging(false)
    add(event.dataTransfer.files)
  }

  return (
    <section aria-label="Tải lên" className="mb-4">
      <div
        data-testid="drop-zone"
        onDragOver={(e) => {
          e.preventDefault()
          setDragging(true)
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={drop}
        className={`flex flex-wrap items-center justify-center gap-3 rounded-lg border-2 border-dashed p-4 text-sm ${dragging ? 'border-primary bg-indigo-50' : 'border-slate-300 bg-white'}`}
      >
        <FileUp className="size-6 text-primary" aria-hidden />
        <p>Kéo thả PDF vào đây, tối đa {MAX_FILES} file, mỗi file ≤ 20 MB</p>
        <select
          aria-label="Danh mục cho file tải lên"
          value={categoryId}
          onChange={(e) => setCategoryId(e.target.value)}
          className="rounded-lg border border-slate-300 bg-white px-2 py-2"
        >
          <option value="">Chưa phân loại</option>
          {categories.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
        <label className="btn-primary focus-within:ring-2">
          Chọn file
          <input
            type="file"
            aria-label="Chọn file PDF"
            accept=".pdf,application/pdf"
            multiple
            className="sr-only"
            onChange={(e) => {
              add(e.target.files)
              e.target.value = ''
            }}
          />
        </label>
      </div>
      {notice && (
        <p role="alert" className="notice-error mt-2">
          {notice}
        </p>
      )}
      {items.length > 0 && (
        <ul className="mt-2 divide-y divide-slate-200 rounded-lg border border-slate-200 bg-white text-sm">
          {items.map((item) => (
            <li key={item.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 px-3 py-2">
              <span className="min-w-0 flex-1 break-all">{item.file.name}</span>
              {item.state === 'waiting' && <span className="text-slate-500">Đang chờ tải</span>}
              {item.state === 'uploading' && (
                <progress max={100} value={item.progress} aria-label={`Tiến trình ${item.file.name}`} />
              )}
              {item.state === 'done' && <span className="text-emerald-700">Đã tải lên</span>}
              {item.message && <span className="text-red-700">{item.message}</span>}
              {item.state === 'duplicate' && (
                <button
                  type="button"
                  onClick={() => enqueue(item, true)}
                  className="cursor-pointer font-semibold text-primary"
                >
                  Vẫn tải lên
                </button>
              )}
              {(item.state === 'duplicate' || item.state === 'failed') && (
                <button
                  type="button"
                  onClick={() => setItems((list) => list.filter((i) => i.id !== item.id))}
                  className="cursor-pointer text-slate-500"
                >
                  Bỏ
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
