import { BookOpen, FileText, Lock, Quote } from 'lucide-react'
import type { ReactNode } from 'react'
import { ThemeSwitch } from '../theme/ThemeSwitch'
import { useTitle } from '../components/useTitle'

const FEATURES = [
  [FileText, 'Tóm tắt có cấu trúc', 'Nắm nhanh nội dung chính của tài liệu dài.'],
  [Quote, 'Hỏi đáp có nguồn và số trang', 'Câu trả lời đi kèm trích dẫn tới đúng trang.'],
  [Lock, 'Tài liệu riêng tư', 'Chỉ bạn xem và quản lý được tài liệu của mình.'],
] as const

export function AuthShell({ title, subtitle, children }: { title: string; subtitle: string; children: ReactNode }) {
  useTitle(title)
  return (
    <div className="grid min-h-screen lg:grid-cols-2">
      <aside className="hidden flex-col justify-center gap-8 bg-hero p-12 text-white lg:flex">
        <p className="flex items-center gap-3 text-2xl font-bold">
          <BookOpen aria-hidden /> Mini MyDocs
        </p>
        <p className="text-3xl leading-snug font-bold">
          Tải PDF hoặc Word lên, AI tóm tắt và trả lời kèm trích dẫn trang
        </p>
        <ul className="space-y-3">
          {FEATURES.map(([Icon, name, text]) => (
            <li key={name} className="flex gap-4 rounded-lg border border-white/20 bg-white/10 p-4">
              <Icon className="size-6 shrink-0" aria-hidden />
              <div>
                <p className="font-semibold">{name}</p>
                <p className="text-sm text-white/80">{text}</p>
              </div>
            </li>
          ))}
        </ul>
      </aside>
      <main className="flex flex-col items-center justify-center gap-4 p-4">
        <div className="w-full max-w-md rounded-lg border border-slate-200 bg-surface p-8 shadow-sm">
          <h1 className="text-2xl font-bold">{title}</h1>
          <p className="mt-1 mb-6 text-slate-600">{subtitle}</p>
          {children}
        </div>
        <ThemeSwitch />
      </main>
    </div>
  )
}
