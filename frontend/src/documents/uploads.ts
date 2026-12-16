import { createContext, useContext } from 'react'

export type UploadItem = {
  id: number
  file: File
  categoryId: string
  progress: number
  state: 'waiting' | 'uploading' | 'done' | 'duplicate' | 'failed'
  message?: string
}

export type Uploads = {
  items: UploadItem[]
  /** Số file đã tải xong từ đầu phiên: đổi giá trị nghĩa là danh sách tài liệu cần tải lại. */
  completed: number
  add: (files: File[], categoryId: string) => void
  retryDuplicate: (item: UploadItem) => void
  remove: (id: number) => void
}

export const UploadContext = createContext<Uploads | null>(null)

export const useUploads = () => useContext(UploadContext)!
