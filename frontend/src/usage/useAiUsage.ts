import { useCallback, useEffect, useState } from 'react'
import { locale } from '../i18n/i18n'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'

/** `date` là ngày theo giờ Việt Nam, dạng YYYY-MM-DD. */
export type UsageDay = { date: string; chat: number; summary: number; wiki: number; tokens: number }
export type AiUsage = {
  quotas: { operation: 'CHAT' | 'SUMMARY' | 'WIKI'; used: number; limit: number }[]
  resetAt: string
  days: UsageDay[]
}

export const number = (value: number) => value.toLocaleString(locale())
export const sum = (days: UsageDay[], value: (day: UsageDay) => number) =>
  days.reduce((total, day) => total + value(day), 0)

/** Tải riêng với phần còn lại của trang: thống kê lỗi thì trang vẫn dùng được. */
export function useAiUsage() {
  const [usage, setUsage] = useState<AiUsage>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let current = true
    api.get<AiUsage>('/ai-usage').then(
      ({ data }) => current && setUsage(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  const retry = useCallback(() => {
    setError('')
    setVersion((v) => v + 1)
  }, [])
  return { usage, error, retry }
}
