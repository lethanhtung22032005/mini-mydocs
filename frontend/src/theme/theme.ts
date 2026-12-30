import { useSyncExternalStore } from 'react'

export type Theme = 'system' | 'light' | 'dark'

/** Khóa này cũng nằm trong script của index.html. */
const KEY = 'mini-mydocs-theme'
const listeners = new Set<() => void>()
const valid = (value: string | null | undefined): Theme => (value === 'light' || value === 'dark' ? value : 'system')

/** Lựa chọn nằm ở <html data-theme>; "theo máy" thì không có thuộc tính này. */
const current = () => valid(document.documentElement.dataset.theme)

function apply(theme: Theme) {
  if (theme === 'system') delete document.documentElement.dataset.theme
  else document.documentElement.dataset.theme = theme
  listeners.forEach((listener) => listener())
}

export function setTheme(theme: Theme) {
  apply(theme)
  try {
    if (theme === 'system') localStorage.removeItem(KEY)
    else localStorage.setItem(KEY, theme)
  } catch {
    // trình duyệt chặn lưu trữ: chỉ mất phần ghi nhớ
  }
}

function onStorage(event: StorageEvent) {
  // key là null khi tab khác xóa toàn bộ dữ liệu trang
  if (event.key === KEY || event.key === null) apply(valid(event.newValue))
}

// Gắn một lần cho cả ứng dụng: lúc đang tải phiên chưa có nút đổi giao diện nhưng vẫn phải nhận
window.addEventListener('storage', onStorage)

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export const useTheme = () => useSyncExternalStore(subscribe, current)
