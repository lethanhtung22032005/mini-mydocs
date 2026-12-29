import { useCallback, useSyncExternalStore } from 'react'
import { MESSAGES } from './messages'

export const LANGS = { vi: 'Tiếng Việt', en: 'English', ja: '日本語' } as const
export type Lang = keyof typeof LANGS

/** Câu tiếng Việt chính là khóa; thiếu bản dịch thì TypeScript báo lỗi ngay. */
export type Key = keyof typeof MESSAGES
/** Câu khai báo ngoài component. Là đối tượng chứ không phải chuỗi để không lỡ hiện ra mà quên dịch. */
export type Message = { readonly key: Key }
export type Params = Record<string, string | number>
export type Translate = (message: Key | Message, params?: Params) => string

const KEY = 'mini-mydocs-lang'
const LOCALES = { vi: 'vi-VN', en: 'en-GB', ja: 'ja-JP' }
const valid = (value: string | null): value is Lang => value !== null && Object.hasOwn(LANGS, value)

/** Lựa chọn đã nhớ, rồi đến ngôn ngữ trình duyệt, rồi tiếng Việt. */
export function detect(saved: string | null, browser: readonly string[]): Lang {
  return [saved, ...browser.map((tag) => tag.slice(0, 2).toLowerCase())].find(valid) ?? 'vi'
}

function read() {
  try {
    return localStorage.getItem(KEY)
  } catch {
    return null // trình duyệt chặn lưu trữ
  }
}

const listeners = new Set<() => void>()
let current: Lang

function apply(lang: Lang) {
  current = lang
  document.documentElement.lang = lang
  listeners.forEach((listener) => listener())
}

apply(detect(read(), navigator.languages))
window.addEventListener('storage', (event) => {
  if (event.key === KEY || event.key === null) apply(detect(event.newValue, navigator.languages))
})

export function setLang(lang: Lang) {
  apply(lang)
  try {
    localStorage.setItem(KEY, lang)
  } catch {
    // chỉ mất phần ghi nhớ
  }
}

/** Cho `toLocaleString` và các hàm định dạng ngày, số. */
export const locale = () => LOCALES[current]

export const msg = (key: Key): Message => ({ key })

/** `{n}` là giá trị, `{n|document|documents}` là chữ theo số ít, số nhiều. */
function translateTo(lang: Lang, message: Key | Message, params: Params = {}) {
  const key = typeof message === 'string' ? message : message.key
  const text: string = lang === 'vi' ? key : MESSAGES[key][lang === 'en' ? 0 : 1]
  return text.replace(/\{(\w+)(?:\|([^|}]*)\|([^|}]*))?\}/g, (_, name: string, one?: string, many?: string) =>
    one === undefined ? String(params[name]) : String(params[name]) === '1' ? one : many!,
  )
}

/** Dùng ngoài lúc vẽ (báo lỗi, toast). Trong component thì dùng `useT` để chữ đổi theo ngay. */
export const translate: Translate = (message, params) => translateTo(current, message, params)

const subscribe = (listener: () => void) => {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export const useLang = () => useSyncExternalStore(subscribe, () => current)

export function useT(): Translate {
  const lang = useLang()
  return useCallback((message, params) => translateTo(lang, message, params), [lang])
}
