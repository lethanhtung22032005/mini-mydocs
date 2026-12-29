import { Monitor, Moon, Sun } from 'lucide-react'
import { useId } from 'react'
import { setTheme, useTheme } from './theme'

const OPTIONS = [
  ['system', 'Theo máy', Monitor],
  ['light', 'Sáng', Sun],
  ['dark', 'Tối', Moon],
] as const

/** `onColor`: đặt trên nền màu đậm (phần đầu trang giới thiệu). */
export function ThemeSwitch({ onColor = false, className = '' }: { onColor?: boolean; className?: string }) {
  const theme = useTheme()
  const name = useId()
  const [edge, on] = onColor
    ? ['border-white/40 text-white', 'has-checked:bg-white/25']
    : ['border-slate-300 text-slate-600', 'has-checked:bg-indigo-50 has-checked:text-link']
  return (
    <div
      role="radiogroup"
      aria-label="Giao diện"
      className={`flex w-fit shrink-0 rounded-full border p-0.5 ${edge} ${className}`}
    >
      {OPTIONS.map(([value, label, Icon]) => (
        <label
          key={value}
          title={label}
          className={`grid size-8 cursor-pointer place-items-center rounded-full has-checked:ring-1 has-checked:ring-current has-focus-visible:outline-2 forced-colors:has-checked:bg-[Highlight] ${on}`}
        >
          <input
            type="radio"
            name={name}
            aria-label={label}
            checked={theme === value}
            onChange={() => setTheme(value)}
            className="sr-only"
          />
          <Icon className="size-4" aria-hidden />
        </label>
      ))}
    </div>
  )
}
