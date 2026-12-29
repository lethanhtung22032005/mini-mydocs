import { useState } from 'react'
import { ErrorState, Loading } from '../components/states'
import { number, sum, useAiUsage, type UsageDay } from './useAiUsage'
import { locale, msg, useT } from '../i18n/i18n'

const turns = (day: UsageDay) => day.chat + day.summary + day.wiki
const tokens = (day: UsageDay) => day.tokens
/** Từ trên xuống dưới cột; chú giải đọc theo chiều ngược lại. */
const PARTS = [
  ['wiki', msg('Trang wiki'), 'bg-wiki'],
  ['summary', msg('Tóm tắt'), 'bg-sum'],
  ['chat', msg('Câu hỏi'), 'bg-chat'],
] as const
/** Cắt chuỗi thay vì dùng Date: ngày đã theo giờ Việt Nam, không đổi theo múi giờ của máy. */
const short = (date: string) => {
  const [month, day] = [date.slice(5, 7), date.slice(8, 10)]
  return locale() === 'vi-VN' ? `${day}/${month}` : `${month}/${day}`
}

/** Biểu đồ sử dụng AI 30 ngày (FR-DSH-06). Hai thang đo khác nhau nên là hai biểu đồ. */
export function AiUsageCharts() {
  const t = useT()
  const { usage, error, retry } = useAiUsage()
  const days = usage?.days ?? []
  const used = days.filter((d) => turns(d) > 0 || d.tokens > 0)
  return (
    <section className="rounded-lg border border-slate-200 bg-surface p-4">
      <h2 className="mb-3 font-bold">{t('Sử dụng AI (30 ngày)')}</h2>
      {error ? (
        <ErrorState message={error} onRetry={retry} />
      ) : !usage ? (
        <Loading />
      ) : used.length === 0 ? (
        <p className="text-sm text-slate-500">{t('Chưa dùng AI trong 30 ngày qua.')}</p>
      ) : (
        <>
          <div className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-2">
            <Columns
              stacked
              title={t('Lượt dùng AI')}
              days={days}
              value={turns}
              detail={(d) =>
                t('{chat} câu hỏi, {summary} tóm tắt, {wiki} trang wiki', {
                  chat: d.chat,
                  summary: d.summary,
                  wiki: d.wiki,
                })
              }
            />
            <Columns
              title={t('Token ước tính')}
              days={days}
              value={tokens}
              detail={(d) => t('{n} token', { n: number(d.tokens) })}
            />
          </div>
          {used.some((d) => turns(d) === 0) && (
            <p className="mt-4 text-sm text-slate-500">
              {t('Số lượt chỉ được đếm từ khi ứng dụng có hạn mức AI theo ngày, nên ngày cũ hơn chỉ có token.')}
            </p>
          )}
          <details className="mt-4 text-sm">
            <summary className="cursor-pointer font-medium text-link">{t('Xem bảng số liệu')}</summary>
            <div className="mt-2 overflow-x-auto">
              <table className="w-full text-right tabular-nums">
                <thead className="text-slate-500">
                  <tr>
                    {[t('Ngày'), t('Câu hỏi'), t('Tóm tắt'), t('Trang wiki'), t('Token')].map((name) => (
                      <th key={name} scope="col" className="px-2 py-1 font-medium first:text-left">
                        {name}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {used.toReversed().map((d) => (
                    <tr key={d.date}>
                      <th scope="row" className="px-2 py-1 text-left font-normal">
                        {short(d.date)}
                      </th>
                      {[d.chat, d.summary, d.wiki, d.tokens].map((n, i) => (
                        <td key={i} className="px-2 py-1">
                          {number(n)}
                        </td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </details>
        </>
      )}
    </section>
  )
}

/** Mốc trên cùng của trục: 2, 4 hoặc 10 nhân lũy thừa 10, để mốc giữa luôn là số nguyên. */
function axisTop(most: number) {
  for (let unit = 1; ; unit *= 10) {
    const top = [2, 4, 10].find((step) => step * unit >= most)
    if (top) return top * unit
  }
}

type ColumnsProps = {
  /** Tách cột theo loại lượt dùng */
  stacked?: boolean
  title: string
  days: UsageDay[]
  value: (day: UsageDay) => number
  detail: (day: UsageDay) => string
}

function Columns({ stacked = false, title, days, value, detail }: ColumnsProps) {
  const t = useT()
  const [active, setActive] = useState<number>()
  const peak = days.reduce((best, day) => (value(day) > value(best) ? day : best))
  const top = axisTop(value(peak))
  const total = number(sum(days, value))
  const summary =
    value(peak) > 0
      ? t('tổng {total}, cao nhất {peak} vào {date}', { total, peak: number(value(peak)), date: short(peak.date) })
      : t('chưa có số liệu')
  const shown = active === undefined ? undefined : days[active]

  return (
    <div>
      <h3 className="mb-3 text-sm text-slate-500">
        {title} · {t('tổng')} <span className="font-medium text-slate-900">{total}</span>
      </h3>
      <div className="flex gap-2 text-xs text-slate-500">
        <div className="flex h-36 flex-col justify-between text-right tabular-nums" aria-hidden>
          {[top, top / 2, 0].map((tick) => (
            <span key={tick} className="leading-none">
              {number(tick)}
            </span>
          ))}
        </div>
        <div className="min-w-0 flex-1">
          <div
            role="img"
            aria-label={t('{title} 30 ngày: {summary}', { title, summary })}
            // chạm thì nhấc tay cũng là "rời": giữ chú thích để còn đọc được
            onPointerLeave={(e) => e.pointerType !== 'touch' && setActive(undefined)}
            className="relative my-1.5 h-33"
          >
            {[0, 50].map((y) => (
              <div key={y} className="absolute inset-x-0 border-t border-slate-100" style={{ top: `${y}%` }} />
            ))}
            <div className="absolute inset-0 flex items-stretch border-b border-slate-300">
              {days.map((day, i) => (
                <div
                  key={day.date}
                  data-day={day.date}
                  onPointerEnter={() => setActive(i)}
                  className={`flex min-w-0 flex-1 items-end px-px ${i === active ? 'bg-slate-100' : ''}`}
                >
                  <div
                    className={`flex w-full flex-col overflow-hidden rounded-t ${stacked ? '' : 'bg-primary'}`}
                    // ngày có dùng thì luôn thấy được cột, dù rất nhỏ so với ngày cao nhất
                    style={{
                      height: `${(value(day) / top) * 100}%`,
                      minHeight:
                        2 * (stacked ? PARTS.filter(([part]) => day[part] > 0).length : Number(value(day) > 0)),
                    }}
                  >
                    {stacked &&
                      PARTS.filter(([part]) => day[part] > 0).map(([part, , color]) => (
                        <div key={part} data-part={part} className={color} style={{ flexGrow: day[part] }} />
                      ))}
                  </div>
                </div>
              ))}
            </div>
            {shown && active !== undefined && (
              <div
                role="tooltip"
                className="pointer-events-none absolute bottom-full z-10 mb-1 w-max max-w-full rounded-lg border border-slate-200 bg-surface px-2.5 py-1.5 text-slate-700 shadow-md"
                style={{
                  left: `${((active + 0.5) / days.length) * 100}%`,
                  // trượt dần từ mép trái sang mép phải để không tràn khung
                  transform: `translateX(-${(active / (days.length - 1)) * 100}%)`,
                }}
              >
                <span className="font-medium text-slate-900">{short(shown.date)}</span>: {detail(shown)}
              </div>
            )}
          </div>
          <div className="flex justify-between" aria-hidden>
            {[0, Math.floor(days.length / 2), days.length - 1].map((i) => (
              <span key={i}>{short(days[i].date)}</span>
            ))}
          </div>
          {stacked && (
            <ul aria-label={t('Chú giải')} className="mt-2 flex flex-wrap gap-x-4 gap-y-1">
              {PARTS.toReversed().map(([part, label, color]) => (
                <li key={part} className="flex items-center gap-1.5">
                  <span className={`size-2.5 rounded-sm ${color}`} aria-hidden />
                  {t(label)}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  )
}
