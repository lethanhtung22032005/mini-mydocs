import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { UploadContext, type UploadItem } from './uploads'
import { translate } from '../i18n/i18n'

const MAX_BYTES = 20 * 1024 * 1024
// 4 byte đầu: %PDF, zip (docx) và OLE2 (doc, cả docx đặt mật khẩu)
const HEADS: Record<string, string[]> = { pdf: ['25504446'], docx: ['504b0304', 'd0cf11e0'], doc: ['d0cf11e0'] }

/** Cùng luật với máy chủ (FR-UPL-02, 03); máy chủ vẫn kiểm tra lại. */
async function problem(file: File) {
  try {
    const extension = /\.(pdf|docx|doc)$/i.exec(file.name)?.[1].toLowerCase()
    const bytes = new Uint8Array(await file.slice(0, 4).arrayBuffer())
    const head = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
    if (!extension || !HEADS[extension].includes(head)) return translate('Chỉ hỗ trợ file PDF hoặc Word')
  } catch {
    return translate('Không đọc được file.')
  }
  if (file.size > MAX_BYTES) return translate('File vượt quá 20 MB.')
}

/**
 * Hàng đợi tải lên nằm ở layout chứ không ở trang: đổi trang không mất tiến trình, còn đăng xuất thì layout bị gỡ
 * và hàng đợi bị hủy, nên file không lọt sang tài khoản đăng nhập sau.
 */
export function UploadProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<UploadItem[]>([])
  const [completed, setCompleted] = useState(0)
  const nextId = useRef(0)
  const queue = useRef(Promise.resolve())
  const cancelled = useRef<AbortController | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    cancelled.current = controller
    return () => controller.abort()
  }, [])

  // Đóng hay tải lại trang lúc này là mất file đang chờ
  const busy = items.some((i) => i.state === 'waiting' || i.state === 'uploading')
  useEffect(() => {
    if (!busy) return
    const ask = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', ask)
    return () => window.removeEventListener('beforeunload', ask)
  }, [busy])

  const change = (id: number, patch: Partial<UploadItem>) =>
    setItems((list) => list.map((item) => (item.id === id ? { ...item, ...patch } : item)))

  async function upload({ id, file, categoryId }: UploadItem, allowDuplicate: boolean) {
    const signal = cancelled.current!.signal
    const invalid = await problem(file)
    if (signal.aborted) return
    if (invalid) return change(id, { state: 'failed', message: invalid })
    change(id, { state: 'uploading', progress: 0 })
    const form = new FormData()
    form.append('file', file)
    if (categoryId) form.append('categoryId', categoryId)
    try {
      await api.post('/documents', form, {
        signal,
        params: allowDuplicate ? { allowDuplicate: true } : undefined,
        onUploadProgress: (e) => change(id, { progress: Math.round((e.loaded / (e.total || file.size || 1)) * 100) }),
      })
      change(id, { state: 'done' })
      setCompleted((n) => n + 1)
    } catch (e) {
      const { code, details } = apiError(e)
      if (code === 'DUPLICATE_DOCUMENT') {
        change(id, {
          state: 'duplicate',
          message: translate('Tài liệu đã tồn tại: {title}', { title: details?.title ?? '' }),
        })
      } else {
        change(id, { state: 'failed', message: errorMessage(e) })
      }
    }
  }

  /** Lần lượt từng file: máy chủ khóa theo người dùng nên gửi song song cũng phải chờ nhau. */
  const enqueue = (item: UploadItem, allowDuplicate = false) => {
    queue.current = queue.current.then(() => upload(item, allowDuplicate))
  }

  const add = (files: File[], categoryId: string) => {
    const added = files.map((file): UploadItem => ({
      id: nextId.current++,
      file,
      categoryId,
      progress: 0,
      state: 'waiting',
    }))
    setItems((current) => [...current.filter((i) => i.state !== 'done'), ...added])
    added.forEach((item) => enqueue(item))
  }

  const queued = useRef(new Set<number>())
  const retryDuplicate = (item: UploadItem) => {
    if (queued.current.has(item.id)) return
    queued.current.add(item.id)
    change(item.id, { state: 'waiting', message: undefined }) // nút biến mất ngay, không bấm lại được
    enqueue(item, true)
  }

  const remove = useCallback((id: number) => setItems((list) => list.filter((i) => i.id !== id)), [])

  return <UploadContext value={{ items, completed, add, retryDuplicate, remove }}>{children}</UploadContext>
}
