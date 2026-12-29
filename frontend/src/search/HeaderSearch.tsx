import { Search } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { useT } from '../i18n/i18n'

export const MAX_QUERY = 500

/** Ô tìm kiếm ngữ nghĩa trên header (FR-RET-07). Đang ở trang kết quả thì hiện lại câu đang tìm. */
export function HeaderSearch() {
  const { pathname } = useLocation()
  const [params] = useSearchParams()
  const current = pathname === '/search' ? (params.get('q') ?? '') : ''
  // key theo câu đang tìm để ô nhập về đúng giá trị khi đổi trang hoặc bấm Back
  return <Box key={current} initial={current} />
}

function Box({ initial }: { initial: string }) {
  const t = useT()
  const [value, setValue] = useState(initial)
  const navigate = useNavigate()
  const submit = (event: FormEvent) => {
    event.preventDefault()
    const q = value.trim()
    if (q) navigate(`/search?${new URLSearchParams({ q })}`)
  }
  return (
    <form role="search" onSubmit={submit} className="relative min-w-0 flex-1 sm:max-w-md">
      <Search
        className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400"
        aria-hidden
      />
      <input
        type="search"
        aria-label={t('Tìm kiếm thông minh')}
        placeholder={t('Tìm theo nội dung tài liệu…')}
        maxLength={MAX_QUERY}
        value={value}
        onChange={(e) => setValue(e.target.value)}
        className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm"
      />
    </form>
  )
}
