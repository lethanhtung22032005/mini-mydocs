import { CircleCheck, FileText, HardDrive, MessageSquare, Sparkles, TriangleAlert, Upload } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { categoryColor } from '../documents/categoryColor'
import { Empty, ErrorState, Loading } from '../components/states'
import { megabytes, STATUS_LABELS, type Doc } from '../documents/types'
import { StudyReminder } from '../study/StudyReminder'
import { AiUsageCharts } from '../usage/AiUsageCharts'
import { locale, useT } from '../i18n/i18n'

type Dashboard = {
  totalDocuments: number
  readyDocuments: number
  failedDocuments: number
  usedBytes: number
  quotaBytes: number
  byCategory: { categoryId: number | null; name: string; color: string; count: number }[]
  recentDocuments: Doc[]
  summaries30d: number
  questions30d: number
}

const card = 'rounded-lg border border-slate-200 bg-surface p-4'

export function DashboardPage() {
  const t = useT()
  const [data, setData] = useState<Dashboard>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let current = true
    api.get<Dashboard>('/dashboard').then(
      (response) => current && setData(response.data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  return (
    <>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold">{t('Dashboard')}</h1>
        {data && data.totalDocuments > 0 && (
          <Link to="/documents" className="btn-primary gap-2">
            <Upload className="size-4" aria-hidden />
            {t('Tải lên tài liệu')}
          </Link>
        )}
      </div>
      {error ? (
        <ErrorState
          message={error}
          onRetry={() => {
            setError('')
            setVersion((v) => v + 1)
          }}
        />
      ) : !data ? (
        <Loading />
      ) : data.totalDocuments === 0 ? (
        <Empty title={t('Bạn chưa có tài liệu nào.')}>
          <Link to="/documents" className="btn-primary">
            {t('Tải lên tài liệu đầu tiên')}
          </Link>
        </Empty>
      ) : (
        <Overview data={data} />
      )}
    </>
  )
}

function Overview({ data }: { data: Dashboard }) {
  const t = useT()
  const tiles = [
    [t('Tổng số tài liệu'), String(data.totalDocuments), FileText, 'bg-docs-soft', 'text-docs'],
    [t('Sẵn sàng'), String(data.readyDocuments), CircleCheck, 'bg-ok-soft', 'text-ok'],
    [t('Lỗi'), String(data.failedDocuments), TriangleAlert, 'bg-bad-soft', 'text-bad'],
    [
      t('Dung lượng'),
      `${megabytes(data.usedBytes)} / ${megabytes(data.quotaBytes)}`,
      HardDrive,
      'bg-cats-soft',
      'text-cats',
    ],
    [t('Bản tóm tắt (30 ngày)'), String(data.summaries30d), Sparkles, 'bg-sum-soft', 'text-sum'],
    [t('Câu hỏi AI (30 ngày)'), String(data.questions30d), MessageSquare, 'bg-chat-soft', 'text-chat'],
  ] as const
  const most = Math.max(1, ...data.byCategory.map((c) => c.count))

  return (
    <div className="space-y-4">
      <StudyReminder />
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-3">
        {tiles.map(([label, value, Icon, soft, ink]) => (
          <section key={label} className={`rounded-lg p-4 ${soft}`}>
            <h2 className={`flex items-center gap-2 text-sm font-semibold ${ink}`}>
              <Icon className="size-5 shrink-0" aria-hidden />
              {label}
            </h2>
            <p className="mt-1 text-2xl font-bold break-words">{value}</p>
          </section>
        ))}
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-4 lg:grid-cols-2">
        <section className={card}>
          <h2 className="mb-3 font-bold">{t('Theo danh mục')}</h2>
          <ul aria-label={t('Tài liệu theo danh mục')} className="space-y-3 text-sm">
            {data.byCategory.map((c) => (
              <li
                key={c.categoryId ?? 'none'}
                title={`${c.categoryId === null ? t('Chưa phân loại') : c.name}: ${t('{n} tài liệu', { n: c.count })}`}
              >
                <div className="mb-1 flex items-center gap-2">
                  <span
                    className="bg-category size-2.5 shrink-0 rounded-full"
                    style={categoryColor(c.color)}
                    aria-hidden
                  />
                  <span className="min-w-0 flex-1 truncate">
                    {c.categoryId === null ? t('Chưa phân loại') : c.name}
                  </span>
                  <span className="font-medium">{c.count}</span>
                </div>
                <div className="h-2 rounded-r bg-slate-100" aria-hidden>
                  <div
                    className="bg-category h-full rounded-r"
                    style={{ ...categoryColor(c.color), width: `${(c.count / most) * 100}%` }}
                  />
                </div>
              </li>
            ))}
          </ul>
        </section>
        <section className={card}>
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="font-bold">{t('Tải lên gần đây')}</h2>
            <Link to="/documents" className="text-sm font-medium text-link">
              {t('Xem tất cả')}
            </Link>
          </div>
          <ul className="divide-y divide-slate-100 text-sm">
            {data.recentDocuments.map((doc) => (
              <li key={doc.id} className="flex items-center justify-between gap-3 py-2">
                <Link to={`/documents/${doc.id}`} className="min-w-0 truncate font-medium hover:text-link">
                  {doc.title}
                </Link>
                <span className="shrink-0 text-xs text-slate-500">
                  {t(STATUS_LABELS[doc.status])} · {new Date(doc.createdAt).toLocaleDateString(locale())}
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>
      <AiUsageCharts />
    </div>
  )
}
