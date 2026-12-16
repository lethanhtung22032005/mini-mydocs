import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import type { Category, DocPage } from './types'

const POLL_DELAY = 3000

export type DocumentFilter = {
  q?: string
  categoryId?: string
  status?: string
  sort: string
  page: number
  size: number
}

/** Giữ kết quả cũ trong lúc tải lại; bỏ phản hồi về muộn của bộ lọc trước. */
export function useDocuments(filter: DocumentFilter) {
  const key = JSON.stringify(filter)
  const [version, setVersion] = useState(0)
  const [result, setResult] = useState<{ data?: DocPage; filter?: DocumentFilter; error?: string }>({})

  useEffect(() => {
    let current = true
    const params = JSON.parse(key) as DocumentFilter
    api.get<DocPage>('/documents', { params }).then(
      ({ data }) => current && setResult({ data, filter: params }),
      (e: unknown) =>
        current &&
        // Đang theo dõi trạng thái mà một lần hỏi lại lỗi thì giữ bảng cũ rồi hỏi tiếp
        setResult((r) => (r.data && JSON.stringify(r.filter) === key ? { ...r } : { error: errorMessage(e) })),
    )
    return () => {
      current = false
    }
  }, [key, version])

  // FR-DOC-06: còn tài liệu đang xử lý thì hỏi lại sau mỗi phản hồi 3 giây
  useEffect(() => {
    if (!result.data?.items.some((d) => d.status === 'UPLOADED' || d.status === 'PROCESSING')) return
    const timer = setTimeout(() => setVersion((v) => v + 1), POLL_DELAY)
    return () => clearTimeout(timer)
  }, [result])

  const reload = useCallback(() => {
    setResult((r) => ({ ...r, error: undefined }))
    setVersion((v) => v + 1)
  }, [])

  return { ...result, reload }
}

export function useCategories() {
  const [categories, setCategories] = useState<Category[]>([])
  useEffect(() => {
    api.get<{ items: Category[] }>('/categories').then(
      ({ data }) => setCategories(data.items),
      () => {}, // không tải được thì chỉ thiếu lựa chọn lọc, danh sách vẫn dùng được
    )
  }, [])
  return categories
}
