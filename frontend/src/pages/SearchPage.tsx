import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { useTitle } from '../components/useTitle'
import { highlight } from '../search/highlight'
import type { SourceState } from '../documents/types'
import { useT } from '../i18n/i18n'

type Hit = { documentId: number; title: string; pageNumber: number; snippet: string; score: number }
type State = { q: string; hits: Hit[] } | { q: string; error: string }

export function SearchPage() {
  const t = useT()
  const q = (useSearchParams()[0].get('q') ?? '').trim()
  const [state, setState] = useState<State>()
  const [version, setVersion] = useState(0)
  useTitle(q ? t('Tìm: {q}', { q }) : t('Tìm kiếm'))

  useEffect(() => {
    if (!q) return
    let current = true
    api.get<{ results: Hit[] }>('/search', { params: { q } }).then(
      (response) => current && setState({ q, hits: response.data.results }),
      (e: unknown) => current && setState({ q, error: errorMessage(e) }),
    )
    return () => {
      current = false
    }
  }, [q, version])

  const shown = state?.q === q ? state : undefined // kết quả của câu cũ không hiện cho câu mới
  const groups = useMemo(() => {
    const byDocument = new Map<number, { title: string; hits: Hit[] }>()
    if (shown && 'hits' in shown) {
      for (const hit of shown.hits) {
        const group = byDocument.get(hit.documentId) ?? { title: hit.title, hits: [] }
        group.hits.push(hit)
        byDocument.set(hit.documentId, group)
      }
    }
    return [...byDocument].map(([id, group]) => ({ id, ...group }))
  }, [shown])

  return (
    <>
      <h1 className="mb-4 text-2xl font-bold">{t('Tìm kiếm thông minh')}</h1>
      {!q ? (
        <Empty title={t('Nhập nội dung cần tìm vào ô tìm kiếm phía trên')} />
      ) : !shown ? (
        <Loading label={t('Đang tìm…')} />
      ) : 'error' in shown ? (
        <ErrorState
          message={shown.error}
          onRetry={() => {
            setState(undefined)
            setVersion((v) => v + 1)
          }}
        />
      ) : groups.length === 0 ? (
        <Empty title={t('Không tìm thấy đoạn nào liên quan')}>
          <p>{t('Thử diễn đạt khác, hoặc kiểm tra tài liệu đã xử lý xong (trạng thái Sẵn sàng) chưa.')}</p>
        </Empty>
      ) : (
        <ul className="space-y-4">
          {groups.map((group) => (
            <li key={group.id} className="rounded-lg border border-slate-200 bg-surface p-4">
              <h2 className="font-semibold">
                <Link
                  to={`/documents/${group.id}?page=${group.hits[0].pageNumber}`}
                  state={{ excerpt: group.hits[0].snippet } satisfies SourceState}
                  className="text-link hover:underline"
                >
                  {group.title}
                </Link>
              </h2>
              <ul className="mt-2 space-y-2">
                {group.hits.map((hit) => (
                  <li key={hit.pageNumber + hit.snippet}>
                    <Link
                      to={`/documents/${hit.documentId}?page=${hit.pageNumber}`}
                      state={{ excerpt: hit.snippet } satisfies SourceState}
                      className="block rounded p-2 hover:bg-slate-50"
                    >
                      <span className="mr-2 text-xs font-medium text-slate-500">
                        {t('Trang {page}', { page: hit.pageNumber })}
                      </span>
                      <span className="text-sm text-slate-700">{highlight(hit.snippet, q)}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
