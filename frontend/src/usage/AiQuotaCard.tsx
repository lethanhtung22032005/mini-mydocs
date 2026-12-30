import { ErrorState, Loading } from '../components/states'
import { number, sum, useAiUsage } from './useAiUsage'
import { msg, useT } from '../i18n/i18n'

const LABELS = { CHAT: msg('Câu hỏi'), SUMMARY: msg('Tóm tắt'), WIKI: msg('Trang wiki') }

/** Hạn mức AI còn lại hôm nay và tổng 30 ngày (FR-PRF-05). */
export function AiQuotaCard() {
  const t = useT()
  const { usage, error, retry } = useAiUsage()
  return (
    <section className="rounded-lg border border-slate-200 bg-surface p-5">
      <h2 className="mb-2 font-bold">{t('Sử dụng AI')}</h2>
      {error ? (
        <ErrorState message={error} onRetry={retry} />
      ) : !usage ? (
        <Loading />
      ) : (
        <div className="space-y-3 text-sm">
          {usage.quotas.map(({ operation, used, limit }) => (
            <div key={operation}>
              <div className="flex justify-between gap-2">
                <span>{t(LABELS[operation])}</span>
                <span className="font-medium">
                  {t('Đã dùng {used} / {limit}, còn {left}', {
                    used: number(used),
                    limit: number(limit),
                    left: number(Math.max(0, limit - used)),
                  })}
                </span>
              </div>
              <progress
                className="w-full"
                max={limit}
                value={Math.min(used, limit)}
                aria-label={t('{name} đã dùng', { name: t(LABELS[operation]) })}
              />
            </div>
          ))}
          <p className="text-slate-500">{t('Lượt mới có từ 00:00 mỗi ngày (giờ Việt Nam).')}</p>
          <p className="border-t border-slate-100 pt-3">
            {t('30 ngày qua: {chat} câu hỏi, {summary} tóm tắt, {wiki} trang wiki, khoảng {tokens} token.', {
              chat: number(sum(usage.days, (d) => d.chat)),
              summary: number(sum(usage.days, (d) => d.summary)),
              wiki: number(sum(usage.days, (d) => d.wiki)),
              tokens: number(sum(usage.days, (d) => d.tokens)),
            })}
          </p>
        </div>
      )}
    </section>
  )
}
