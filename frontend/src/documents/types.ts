import { msg, type Message } from '../i18n/i18n'
export type Status = 'UPLOADED' | 'PROCESSING' | 'READY' | 'FAILED'

export type Category = { id: number; name: string; color: string }

/** `documentCount` chỉ có ở GET /tags. */
export type Tag = { id: number; name: string; documentCount?: number }

export type Doc = {
  id: number
  title: string
  originalName: string
  category: Category | null
  pageCount: number | null
  sizeBytes: number
  status: Status
  errorMessage: string | null
  createdAt: string
  favorite: boolean
  tags: Tag[]
  /** PDF scan, chữ do máy nhận dạng. */
  ocr?: boolean
}

export type DocPage = { items: Doc[]; page: number; size: number; totalItems: number; totalPages: number }

export const STATUS_LABELS: Record<Status, Message> = {
  UPLOADED: msg('Đã tải lên'),
  PROCESSING: msg('Đang xử lý'),
  READY: msg('Sẵn sàng'),
  FAILED: msg('Lỗi'),
}

export const formatSize = (bytes: number) =>
  bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`

/** Tổng dung lượng, tính theo MB; ít quá thì hiện KB, kẻo có tệp rồi mà vẫn ghi "0 MB". */
export const megabytes = (bytes: number) => {
  const rounded = Number((bytes / 1024 / 1024).toFixed(1))
  return bytes > 0 && rounded === 0 ? formatSize(bytes) : `${rounded} MB`
}

/** Dữ liệu kèm theo liên kết tới trang tài liệu: đoạn cần tô sáng ở trang `?page=`. */
export type SourceState = { excerpt: string }
