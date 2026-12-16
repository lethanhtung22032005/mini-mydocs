import { useEffect } from 'react'

/** Bỏ qua khi chưa có tên, để trang con tự đặt (vd. tên tài liệu). */
export function useTitle(title: string | undefined) {
  useEffect(() => {
    if (title) document.title = `${title} – Mini MyDocs`
  }, [title])
}
