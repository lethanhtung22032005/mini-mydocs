import { Languages } from 'lucide-react'
import { LANGS, setLang, useLang, useT, type Lang } from './i18n'

/** `onColor`: đặt trên nền màu đậm (phần đầu trang giới thiệu). */
export function LanguageSwitch({ onColor = false, className = '' }: { onColor?: boolean; className?: string }) {
  const lang = useLang()
  const t = useT()
  return (
    <label
      className={`relative flex w-fit shrink-0 items-center rounded-full border has-focus-visible:outline-2 ${
        onColor ? 'border-white/40 text-white' : 'border-slate-300 text-slate-600'
      } ${className}`}
    >
      <Languages className="pointer-events-none absolute left-2.5 size-4" aria-hidden />
      <select
        aria-label={t('Ngôn ngữ')}
        value={lang}
        onChange={(e) => setLang(e.target.value as Lang)}
        className="h-9 cursor-pointer rounded-full bg-transparent pr-2 pl-8 text-sm font-medium outline-none"
      >
        {Object.entries(LANGS).map(([value, name]) => (
          // danh sách xổ ra nằm trên nền của trình duyệt, không phải nền của header
          <option key={value} value={value} lang={value} className="bg-surface text-slate-900">
            {name}
          </option>
        ))}
      </select>
    </label>
  )
}
