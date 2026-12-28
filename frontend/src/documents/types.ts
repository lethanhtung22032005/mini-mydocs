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
}

export type DocPage = { items: Doc[]; page: number; size: number; totalItems: number; totalPages: number }

export const STATUS_LABELS: Record<Status, string> = {
  UPLOADED: 'Đã tải lên',
  PROCESSING: 'Đang xử lý',
  READY: 'Sẵn sàng',
  FAILED: 'Lỗi',
}

export const formatSize = (bytes: number) =>
  bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`
