import { GraduationCap } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { useT } from '../i18n/i18n'

/** Dòng nhắc trên Dashboard; không có thẻ đến hạn hoặc tải lỗi thì không hiện gì. */
export function StudyReminder() {
  const t = useT()
  const [due, setDue] = useState(0)

  useEffect(() => {
    let current = true
    api.get<{ due?: number }>('/study').then(
      ({ data }) => current && setDue(data.due ?? 0),
      () => {},
    )
    return () => {
      current = false
    }
  }, [])

  if (!due) return null
  return (
    <Link
      to="/study?review=all"
      className="flex flex-wrap items-center gap-3 rounded-lg bg-study-soft p-4 font-semibold text-study"
    >
      <GraduationCap className="size-5 shrink-0" aria-hidden />
      <span className="flex-1">{t('{n} thẻ cần ôn hôm nay', { n: due })}</span>
      <span className="text-sm">{t('Bắt đầu ôn')}</span>
    </Link>
  )
}
