import { FileUp } from 'lucide-react'
import { useEffect, useState, type DragEvent } from 'react'
import type { Category } from './types'
import { useUploads } from './uploads'

const MAX_FILES = 10

export function UploadPanel({ categories }: { categories: Category[] }) {
  const { items, add, retryDuplicate, remove } = useUploads()
  const [categoryId, setCategoryId] = useState('')
  const [notice, setNotice] = useState('')
  const [dragging, setDragging] = useState(false)

  // Thả trượt ra ngoài vùng thì trình duyệt sẽ mở file và mất cả phiên tải
  useEffect(() => {
    const block = (e: Event) => {
      if ((e as globalThis.DragEvent).dataTransfer?.types.includes('Files')) e.preventDefault()
    }
    window.addEventListener('dragover', block)
    window.addEventListener('drop', block)
    return () => {
      window.removeEventListener('dragover', block)
      window.removeEventListener('drop', block)
    }
  }, [])

  function choose(files: FileList | null) {
    const list = Array.from(files ?? [])
    if (!list.length) return
    if (list.length > MAX_FILES) return setNotice(`Mỗi lần chỉ tải tối đa ${MAX_FILES} file.`)
    setNotice('')
    add(list, categoryId)
  }

  function drop(event: DragEvent) {
    event.preventDefault()
    setDragging(false)
    choose(event.dataTransfer.files)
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
        <p>Kéo thả PDF hoặc Word vào đây, tối đa {MAX_FILES} file, mỗi file ≤ 20 MB</p>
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
            aria-label="Chọn file PDF hoặc Word"
            accept=".pdf,.docx,.doc,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            multiple
            className="sr-only"
            onChange={(e) => {
              choose(e.target.files)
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
                  onClick={() => retryDuplicate(item)}
                  className="cursor-pointer font-semibold text-primary"
                >
                  Vẫn tải lên
                </button>
              )}
              {(item.state === 'duplicate' || item.state === 'failed') && (
                <button type="button" onClick={() => remove(item.id)} className="cursor-pointer text-slate-500">
                  {item.state === 'duplicate' ? 'Hủy' : 'Bỏ'}
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
