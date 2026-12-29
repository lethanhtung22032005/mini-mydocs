import { Eye, EyeOff } from 'lucide-react'
import { useId, useState, type ComponentPropsWithRef } from 'react'
import { useT } from '../i18n/i18n'

type Props = ComponentPropsWithRef<'input'> & { label: string; hint?: string; error?: string }

export function Field({ label, hint, error, type, ...input }: Props) {
  const t = useT()
  const id = useId()
  const [visible, setVisible] = useState(false)
  const password = type === 'password'
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={password && visible ? 'text' : type}
          aria-invalid={!!error}
          aria-describedby={`${id}-note`}
          className={`w-full rounded-lg border bg-surface px-3 py-2.5 ${password ? 'pr-11' : ''} ${error ? 'border-red-600' : 'border-slate-300'}`}
          {...input}
        />
        {password && (
          <button
            type="button"
            aria-label={visible ? t('Ẩn ký tự') : t('Hiện ký tự')}
            onClick={() => setVisible(!visible)}
            className="absolute inset-y-0 right-0 px-3 text-slate-500"
          >
            {visible ? <EyeOff className="size-5" /> : <Eye className="size-5" />}
          </button>
        )}
      </div>
      <div id={`${id}-note`} className="mt-1 text-sm">
        {hint && <p className="text-slate-500">{hint}</p>}
        {error && <p className="text-red-700">{error}</p>}
      </div>
    </div>
  )
}
