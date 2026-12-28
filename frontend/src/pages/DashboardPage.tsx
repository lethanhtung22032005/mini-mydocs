import { Upload } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { STATUS_LABELS, type Doc } from '../documents/types'
import { AiUsageCharts } from '../usage/AiUsageCharts'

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

const card = 'rounded-lg border border-slate-200 bg-white p-4'
const megabytes = (bytes: number) => `${Number((bytes / 1024 / 1024).toFixed(1))} MB`

export function DashboardPage() {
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
        <h1 className="text-2xl font-bold">Dashboard</h1>
        {data && data.totalDocuments > 0 && (
          <Link to="/documents" className="btn-primary gap-2">
            <Upload className="size-4" aria-hidden />
            Tải lên tài liệu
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
        <Empty title="Bạn chưa có tài liệu nào.">
          <Link to="/documents" className="btn-primary">
            Tải lên tài liệu đầu tiên
          </Link>
        </Empty>
      ) : (
        <Overview data={data} />
      )}
    </>
  )
}

function Overview({ data }: { data: Dashboard }) {
  const tiles = [
    ['Tổng số tài liệu', String(data.totalDocuments)],
    ['Sẵn sàng', String(data.readyDocuments)],
    ['Lỗi', String(data.failedDocuments)],
    ['Dung lượng', `${megabytes(data.usedBytes)} / ${megabytes(data.quotaBytes)}`],
    ['Bản tóm tắt (30 ngày)', String(data.summaries30d)],
    ['Câu hỏi AI (30 ngày)', String(data.questions30d)],
  ]
  const most = Math.max(1, ...data.byCategory.map((c) => c.count))

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-3">
        {tiles.map(([label, value]) => (
          <section key={label} className={card}>
            <h2 className="text-sm text-slate-500">{label}</h2>
            <p className="mt-1 text-2xl font-bold break-words">{value}</p>
          </section>
        ))}
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-4 lg:grid-cols-2">
        <section className={card}>
          <h2 className="mb-3 font-bold">Theo danh mục</h2>
          {/* Một chuỗi số liệu nên chỉ một màu; chấm màu là màu người dùng đặt cho danh mục */}
          <ul aria-label="Tài liệu theo danh mục" className="space-y-3 text-sm">
            {data.byCategory.map((c) => (
              <li key={c.categoryId ?? 'none'} title={`${c.name}: ${c.count} tài liệu`}>
                <div className="mb-1 flex items-center gap-2">
                  <span className="size-2.5 shrink-0 rounded-full" style={{ background: c.color }} aria-hidden />
                  <span className="min-w-0 flex-1 truncate">{c.name}</span>
                  <span className="font-medium">{c.count}</span>
                </div>
                <div className="h-2" aria-hidden>
                  <div className="h-full rounded-r bg-primary" style={{ width: `${(c.count / most) * 100}%` }} />
                </div>
              </li>
            ))}
          </ul>
        </section>
        <section className={card}>
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="font-bold">Tải lên gần đây</h2>
            <Link to="/documents" className="text-sm font-medium text-primary">
              Xem tất cả
            </Link>
          </div>
          <ul className="divide-y divide-slate-100 text-sm">
            {data.recentDocuments.map((doc) => (
              <li key={doc.id} className="flex items-center justify-between gap-3 py-2">
                <Link to={`/documents/${doc.id}`} className="min-w-0 truncate font-medium hover:text-primary">
                  {doc.title}
                </Link>
                <span className="shrink-0 text-xs text-slate-500">
                  {STATUS_LABELS[doc.status]} · {new Date(doc.createdAt).toLocaleDateString('vi-VN')}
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
